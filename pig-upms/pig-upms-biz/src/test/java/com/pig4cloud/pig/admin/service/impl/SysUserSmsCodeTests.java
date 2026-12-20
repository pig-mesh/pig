package com.pig4cloud.pig.admin.service.impl;

import com.pig4cloud.pig.admin.api.dto.RegisterUserDTO;
import com.pig4cloud.pig.admin.mapper.SysUserMapper;
import com.pig4cloud.pig.common.core.constant.CacheConstants;
import com.pig4cloud.pig.common.core.util.R;
import com.pig4cloud.pig.common.core.util.SpringContextHolder;
import com.pig4cloud.pig.common.security.captcha.CaptchaResult;
import com.pig4cloud.pig.common.security.captcha.CaptchaValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 短信验证码必须一次性消费，防止 4 位验证码被重复尝试爆破。
 */
class SysUserSmsCodeTests {

	private static final String KEY = "SMS_CODE_KEY:SMS@13800138000";

	private static final String RESEND_KEY = "SMS_RESEND_KEY:SMS@13800138000";

	@SuppressWarnings("unchecked")
	private final RedisTemplate<String, Object> redis = mock(RedisTemplate.class);

	@SuppressWarnings("unchecked")
	private final ValueOperations<String, Object> values = mock(ValueOperations.class);

	private final Map<String, Object> cache = new HashMap<>();

	@AfterEach
	void cleanup() {
		RequestContextHolder.resetRequestAttributes();
		new SpringContextHolder().postProcessBeanFactory(null);
		SpringContextHolder.clearHolder();
	}

	@Test
	void wrongCodeConsumesSmsCodeForRegisterAndForgetPassword() {
		SysUserServiceImpl service = newService();
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));

		cache.put(KEY, "1234");
		assertThat(service.registerUser(dto("0000")).isOk()).isFalse();
		// 猜错一次后验证码已作废，正确的码也不能再用
		assertThat(service.registerUser(dto("1234")).isOk()).isFalse();
		assertThat(cache).doesNotContainKey(KEY);

		cache.put(KEY, "1234");
		assertThat(service.forgetUserPassword(dto(null), "0000").isOk()).isFalse();
		assertThat(service.forgetUserPassword(dto(null), "1234").isOk()).isFalse();
		assertThat(cache).doesNotContainKey(KEY);
	}

	@Test
	void resendsWhileOldCodeIsValidButRejectsAnImmediateRepeat() {
		SysMessageServiceImpl service = messageService();
		doReturn(R.ok()).when(service).sendSms(any());
		cache.put(KEY, "1234");

		assertThat(service.sendSmsCode("13800138000", false, "math", "first").isOk()).isTrue();
		verify(values).set(eq(KEY), anyString(), eq(180L), eq(TimeUnit.SECONDS));
		verify(redis).expire(CacheConstants.DEFAULT_CODE_KEY + "IP_LIMIT:127.0.0.1", 90L, TimeUnit.SECONDS);
		cache.remove(KEY);
		assertThat(service.sendSmsCode("13800138000", false, "math", "second").isOk()).isFalse();
		verify(service).sendSms(any());
	}

	@Test
	void rejectedSendPreservesPreviousCodeAndAllowsRetry() {
		SysMessageServiceImpl service = messageService();
		doReturn(R.failed("channel missing"), R.ok()).when(service).sendSms(any());
		cache.put(KEY, "1234");

		assertThat(service.sendSmsCode("13800138000", false, "math", "first").isOk()).isFalse();
		assertThat(cache).containsEntry(KEY, "1234").doesNotContainKey(RESEND_KEY);
		assertThat(service.sendSmsCode("13800138000", false, "math", "second").isOk()).isTrue();
		verify(service, times(2)).sendSms(any());
		verify(values).set(eq(KEY), anyString(), eq(180L), eq(TimeUnit.SECONDS));
	}

	@Test
	void channelExceptionDoesNotInvalidatePreviousCodeOrBlockRetry() {
		SysMessageServiceImpl service = messageService();
		doThrow(new IllegalStateException("channel unavailable")).when(service).sendSms(any());
		cache.put(KEY, "1234");

		assertThatThrownBy(() -> service.sendSmsCode("13800138000", false, "math", "first"))
			.isInstanceOf(IllegalStateException.class);
		assertThat(cache).containsEntry(KEY, "1234").doesNotContainKey(RESEND_KEY);
	}

	@Test
	void rejectsRequestsOverTheConfiguredIpLimitBeforeSending() {
		SysMessageServiceImpl service = messageService();
		when(values.increment(anyString(), anyLong())).thenReturn(3L);
		assertThat(service.sendSmsCode("13800138000", false, "math", "first").isOk()).isFalse();
		verify(service, never()).sendSms(any());
		assertThat(cache).doesNotContainKey(RESEND_KEY);
	}

	@SuppressWarnings("unchecked")
	private SysMessageServiceImpl messageService() {
		setupRedis();
		RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
		when(values.increment(anyString(), anyLong())).thenReturn(1L);
		when(values.get(anyString())).thenAnswer(call -> cache.get(call.getArgument(0)));
		doAnswer(call -> {
			cache.put(call.getArgument(0), call.getArgument(1));
			return null;
		}).when(values).set(anyString(), any(), anyLong(), any(TimeUnit.class));
		when(values.setIfAbsent(eq(RESEND_KEY), anyString(), eq(60L), eq(TimeUnit.SECONDS)))
			.thenAnswer(call -> cache.putIfAbsent(RESEND_KEY, call.getArgument(1)) == null);
		when(redis.execute(any(RedisScript.class), anyList(), any())).thenAnswer(call -> {
			List<String> keys = call.getArgument(1);
			return cache.remove(keys.get(0), call.getArgument(2)) ? 1L : 0L;
		});
		CaptchaValidator validator = mock(CaptchaValidator.class);
		when(validator.validate(anyString(), anyString())).thenReturn(CaptchaResult.ok());
		return spy(new SysMessageServiceImpl(null, null, null, mock(SysUserMapper.class), null, null, validator));
	}

	private void setupRedis() {
		when(redis.opsForValue()).thenReturn(values);
		when(values.getAndDelete(anyString())).thenAnswer(invocation -> cache.remove(invocation.getArgument(0)));

		DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
		StaticMessageSource messages = new StaticMessageSource();
		messages.setUseCodeAsDefaultMessage(true);
		factory.registerSingleton("pigMessageSource", messages);
		factory.registerSingleton("redisTemplate", redis);
		var manager = new ConcurrentMapCacheManager(CacheConstants.PARAMS_DETAILS);
		var params = manager.getCache(CacheConstants.PARAMS_DETAILS);
		params.put("SMS_CODE_TIME", "180");
		params.put("SMS_IP_LIMIT_TIMES", "2");
		params.put("IP_SEND_LIMIT_TIME", "90");
		factory.registerSingleton("cacheManager", manager);
		new SpringContextHolder().postProcessBeanFactory(factory);
	}

	private SysUserServiceImpl newService() {
		setupRedis();
		SysUserServiceImpl service = org.mockito.Mockito.mock(SysUserServiceImpl.class,
				org.mockito.Mockito.withSettings().defaultAnswer(org.mockito.Mockito.CALLS_REAL_METHODS));
		org.springframework.test.util.ReflectionTestUtils.setField(service, "captchaValidator",
				new CaptchaValidator(null, redis));
		return service;
	}

	private RegisterUserDTO dto(String code) {
		RegisterUserDTO dto = new RegisterUserDTO();
		dto.setUsername("attacker");
		dto.setPhone("13800138000");
		dto.setCode(code);
		return dto;
	}

}
