package com.pig4cloud.pig.admin.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pig4cloud.pig.admin.api.dto.RegisterUserDTO;
import com.pig4cloud.pig.admin.api.dto.UserDTO;
import com.pig4cloud.pig.admin.api.entity.SysUser;
import com.pig4cloud.pig.admin.mapper.SysUserMapper;
import com.pig4cloud.pig.common.core.util.R;
import com.pig4cloud.pig.common.core.util.SpringContextHolder;
import com.pig4cloud.pig.common.security.captcha.CaptchaResult;
import com.pig4cloud.pig.common.security.captcha.CaptchaValidator;
import com.pig4cloud.pig.common.security.service.PigUser;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SysUserPasswordTests {

	private final SysUserServiceImpl service = mock(SysUserServiceImpl.class, CALLS_REAL_METHODS);

	private final Object previousFactory = ReflectionTestUtils.getField(SpringContextHolder.class, "beanFactory");

	@BeforeEach
	void setUp() {
		var messages = new ResourceBundleMessageSource();
		messages.setBasename("i18n/messages");
		var factory = new DefaultListableBeanFactory();
		factory.registerSingleton("pigMessageSource", messages);
		new SpringContextHolder().postProcessBeanFactory(factory);

		TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "user"), SysUser.class);
		var user = new SysUser();
		user.setUserId(1L);
		user.setPassword(new BCryptPasswordEncoder(4).encode("current"));
		var mapper = mock(SysUserMapper.class);
		when(mapper.selectById(1L)).thenReturn(user);
		ReflectionTestUtils.setField(service, "baseMapper", mapper);
		doReturn(true).when(service).update(any(Wrapper.class));

		var principal = mock(PigUser.class);
		when(principal.getId()).thenReturn(user.getUserId());
		SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null));
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
		ReflectionTestUtils.setField(SpringContextHolder.class, "beanFactory", previousFactory);
	}

	@Test
	void bindsBothNewPasswordsWithoutSerializingThem() throws Exception {
		var mapper = new ObjectMapper();
		String request = """
				{"newpassword1":"abcdefgh12","newpassword2":"abcdefgh13"}
				""";
		var personal = mapper.readValue(request, UserDTO.class);
		var reset = mapper.readValue(request, RegisterUserDTO.class);
		assertThat(personal.getNewpassword1()).isEqualTo("abcdefgh12");
		assertThat(personal.getNewpassword2()).isEqualTo("abcdefgh13");
		assertThat(reset.getNewpassword1()).isEqualTo("abcdefgh12");
		assertThat(reset.getNewpassword2()).isEqualTo("abcdefgh13");
		assertThat(mapper.writeValueAsString(personal)).doesNotContain("newpassword1", "newpassword2");
		assertThat(mapper.writeValueAsString(reset)).doesNotContain("newpassword1", "newpassword2");
	}

	@ParameterizedTest
	@ValueSource(ints = { 10, 11, 12 })
	void acceptsMatchingPasswordsWithinBounds(int length) {
		String password = "a".repeat(length - 1) + "1";
		assertThat(changePassword(password, password).isOk()).isTrue();
		verify(service).update(any(Wrapper.class));
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "abcdefg12", "abcdefghijk12", "          " })
	void rejectsInvalidLengthOrBlankPassword(String password) {
		assertThat(changePassword(password, password).isOk()).isFalse();
		verify(service, never()).update(any(Wrapper.class));
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = { "abcdefgh12X", "abcdefgh13", "Abcdefgh12" })
	void rejectsMissingOrDifferentConfirmation(String confirmation) {
		assertThat(changePassword("abcdefgh12", confirmation).isOk()).isFalse();
		verify(service, never()).update(any(Wrapper.class));
	}

	@Test
	void resetAndRecoveryAlsoRequireMatchingNewPasswords() {
		var dto = new RegisterUserDTO();
		dto.setUsername("user");
		dto.setPassword("current");
		dto.setPhone("test-phone");
		dto.setNewpassword1("abcdefgh12");
		dto.setNewpassword2("abcdefgh13");
		doReturn(R.ok(true)).when(service).checkPassword(dto.getUsername(), dto.getPassword());
		var captcha = mock(CaptchaValidator.class);
		when(captcha.validateSms(anyString(), anyString())).thenReturn(CaptchaResult.ok());
		ReflectionTestUtils.setField(service, "captchaValidator", captcha);

		assertThat(service.resetUserPassword(dto).isOk()).isFalse();
		assertThat(service.forgetUserPassword(dto, "code").isOk()).isFalse();
		verify(service, never()).update(any(Wrapper.class));
	}

	private R<?> changePassword(String password, String confirmation) {
		var dto = new UserDTO();
		dto.setPassword("current");
		dto.setNewpassword1(password);
		dto.setNewpassword2(confirmation);
		return service.changePassword(dto);
	}

}
