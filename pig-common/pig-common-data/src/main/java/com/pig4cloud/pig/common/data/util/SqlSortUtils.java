/*
 *    Copyright (c) 2018-2025, lengleng All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * Redistributions of source code must retain the above copyright notice,
 * this list of conditions and the following disclaimer.
 * Redistributions in binary form must reproduce the above copyright
 * notice, this list of conditions and the following disclaimer in the
 * documentation and/or other materials provided with the distribution.
 * Neither the name of the pig4cloud.com developer nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 * Author: lengleng (wangiegie@gmail.com)
 */

package com.pig4cloud.pig.common.data.util;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 校验表名和字段名。只有排序字段允许表别名前缀。
 * <p>
 * 业务层仍需限制允许操作的表和字段。
 */
public final class SqlSortUtils {

	private static final String IDENTIFIER_REGEX = "[A-Za-z_][A-Za-z0-9_]*";

	private static final Pattern IDENTIFIER = Pattern.compile(IDENTIFIER_REGEX);

	private static final Pattern SORT_COLUMN = Pattern.compile(IDENTIFIER_REGEX + "(?:\\." + IDENTIFIER_REGEX + ")?");

	private SqlSortUtils() {
	}

	/**
	 * 校验建表时使用的单个标识符，不允许表别名前缀。
	 * @param name 待校验的表名或字段名
	 * @return 名称符合标识符规则时返回 {@code true}，为空或不合法时返回 {@code false}
	 */
	public static boolean isValidIdentifier(String name) {
		return Objects.nonNull(name) && IDENTIFIER.matcher(name).matches();
	}

	/**
	 * 校验单个排序字段。多个字段应由调用方拆分后分别校验。
	 * @param column 前端传入的排序字段
	 * @return 是否为合法的字段名或别名限定字段名
	 */
	public static boolean isValidColumn(String column) {
		return column != null && SORT_COLUMN.matcher(column).matches();
	}

}
