/*
 *
 *      Copyright (c) 2018-2025, lengleng All rights reserved.
 *
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice,
 *  this list of conditions and the following disclaimer.
 *  Redistributions in binary form must reproduce the above copyright
 *  notice, this list of conditions and the following disclaimer in the
 *  documentation and/or other materials provided with the distribution.
 *  Neither the name of the pig4cloud.com developer nor the names of its
 *  contributors may be used to endorse or promote products derived from
 *  this software without specific prior written permission.
 *  Author: lengleng (wangiegie@gmail.com)
 *
 */

package com.pig4cloud.pig.admin.service.impl;

import cn.hutool.core.codec.Base62;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.pig4cloud.pig.admin.api.dto.ApiKeyCreateDTO;
import com.pig4cloud.pig.admin.api.entity.SysApiKey;
import com.pig4cloud.pig.admin.mapper.SysApiKeyMapper;
import com.pig4cloud.pig.admin.service.SysApiKeyService;
import com.pig4cloud.pig.admin.service.SysUserService;
import com.pig4cloud.pig.common.core.constant.CacheConstants;
import com.pig4cloud.pig.common.core.constant.enums.YesNoEnum;
import com.pig4cloud.pig.common.core.util.R;
import com.pig4cloud.pig.common.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/**
 * API密钥管理 Service 实现
 *
 * @author lengleng
 * @date 2026-03-23
 */
@Service
@RequiredArgsConstructor
public class SysApiKeyServiceImpl extends ServiceImpl<SysApiKeyMapper, SysApiKey> implements SysApiKeyService {

	private static final String API_KEY_PREFIX = "sk-";

	private static final SecureRandom SECURE_RANDOM = new SecureRandom();

	private static final int MAX_KEYS_PER_USER = 5;

	private final SysUserService userService;

	private final CacheManager cacheManager;

	/**
	 * 校验密码、数量上限，生成并持久化 API Key
	 */
	@Override
	public R<String> createApiKey(ApiKeyCreateDTO dto) {
		String username = SecurityUtils.getUser().getUsername();
		R checkResult = userService.checkPassword(username, dto.getPassword());
		if (!(boolean) checkResult.getData()) {
			return R.failed("密码验证失败");
		}

		Long userId = SecurityUtils.getUser().getId();
		long count = this.count(Wrappers.<SysApiKey>lambdaQuery().eq(SysApiKey::getUserId, userId));
		if (count >= MAX_KEYS_PER_USER) {
			return R.failed("每个用户最多创建" + MAX_KEYS_PER_USER + "个API密钥");
		}

		byte[] randomBytes = new byte[32];
		SECURE_RANDOM.nextBytes(randomBytes);
		String rawKey = API_KEY_PREFIX + Base62.encode(randomBytes);

		SysApiKey apiKey = new SysApiKey();
		apiKey.setName(dto.getName());
		apiKey.setAllowedIps(dto.getAllowedIps());
		apiKey.setExpiresAt(dto.getExpiresAt());
		apiKey.setApiKeyHash(sha256(rawKey));
		apiKey.setUserId(userId);
		apiKey.setUsername(username);
		apiKey.setStatus("0");
		this.save(apiKey);

		return R.ok(rawKey);
	}

	/**
	 * 校验归属权，白名单更新字段，在事务内清除对应缓存
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R<Void> updateApiKey(SysApiKey apiKey) {
		SysApiKey existing = this.getById(apiKey.getId());
		if (existing == null || !existing.getUserId().equals(SecurityUtils.getUser().getId())) {
			return R.failed("无权操作");
		}
		SysApiKey update = new SysApiKey();
		update.setId(apiKey.getId());
		update.setName(apiKey.getName());
		update.setAllowedIps(apiKey.getAllowedIps());
		update.setExpiresAt(apiKey.getExpiresAt());
		update.setStatus(apiKey.getStatus());
		if (!this.updateById(update)) {
			return R.failed("更新API密钥失败");
		}
		evictApiKeyCache(existing.getApiKeyHash());
		return R.ok();
	}

	/**
	 * 校验归属权，删除记录，在事务内清除对应缓存
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R<Void> deleteApiKey(Long id) {
		SysApiKey existing = this.getById(id);
		if (existing == null || !existing.getUserId().equals(SecurityUtils.getUser().getId())) {
			return R.failed("无权操作");
		}
		if (!this.removeById(id)) {
			return R.failed("删除API密钥失败");
		}
		evictApiKeyCache(existing.getApiKeyHash());
		return R.ok();
	}

	/**
	 * 批量删除并在事务内逐个清除缓存
	 */
	@Override
	@Transactional(rollbackFor = Exception.class)
	public R<Boolean> deleteBatchApiKey(Long[] ids) {
		List<Long> idList = Objects.isNull(ids) ? List.of() : Arrays.stream(ids).filter(Objects::nonNull).distinct().toList();
		if (idList.isEmpty()) {
			return R.failed(false, "删除API密钥失败");
		}
		List<SysApiKey> keys = this.listByIds(idList);
		if (keys.isEmpty() || !this.removeBatchByIds(keys.stream().map(SysApiKey::getId).toList())) {
			return R.failed(false, "删除API密钥失败");
		}
		keys.forEach(key -> evictApiKeyCache(key.getApiKeyHash()));
		return R.ok(true);
	}

	/**
	 * 管理员分页查询，按 username 模糊过滤
	 */
	@Override
	public R page(Page page, SysApiKey query) {
		return R.ok(this.page(page,
				Wrappers.<SysApiKey>lambdaQuery()
					.like(StrUtil.isNotBlank(query.getUsername()), SysApiKey::getUsername, query.getUsername())
					.orderByDesc(SysApiKey::getCreateTime)));
	}

	/**
	 * 按哈希查询有效的 API Key，命中时回填共享缓存
	 * @param hash API Key 的 SHA-256 哈希值
	 * @return 状态正常且未逻辑删除的 {@link SysApiKey}；入参为空白、记录不存在或已禁用时返回 {@code null}
	 */
	@Override
	public SysApiKey getActiveByHash(String hash) {
		if (StrUtil.isBlank(hash)) {
			return null;
		}
		SysApiKey apiKey = this.getOne(Wrappers.<SysApiKey>lambdaQuery()
			.eq(SysApiKey::getApiKeyHash, hash)
			.eq(SysApiKey::getStatus, YesNoEnum.NO.getCode()));
		if (Objects.nonNull(apiKey)) {
			apiKeyCache().put(hash, apiKey);
		}
		return apiKey;
	}

	@Override
	public void evictApiKeyCache(String hash) {
		// 在事务提交前清除缓存，清理失败时数据库变更同步回滚
		apiKeyCache().evict(hash);
	}

	private Cache apiKeyCache() {
		return Objects.requireNonNull(cacheManager.getCache(CacheConstants.API_KEY_DETAILS), "API Key cache missing");
	}

	public static String sha256(String input) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		}
		catch (NoSuchAlgorithmException e) {
			throw new RuntimeException("SHA-256 algorithm not available", e);
		}
	}

}
