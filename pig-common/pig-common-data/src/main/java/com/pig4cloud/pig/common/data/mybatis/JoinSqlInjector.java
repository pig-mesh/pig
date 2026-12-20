package com.pig4cloud.pig.common.data.mybatis;

import com.baomidou.mybatisplus.core.injector.AbstractMethod;
import com.baomidou.mybatisplus.core.injector.AbstractSqlInjector;
import com.baomidou.mybatisplus.core.injector.ISqlInjector;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.github.yulichang.injector.MPJSqlInjector;
import org.apache.ibatis.session.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * MPJ 会原地修改方法列表，使用副本兼容返回只读列表的自定义注入器。
 */
public class JoinSqlInjector extends MPJSqlInjector {

	/**
	 * 在 MyBatis-Plus 默认方法的基础上注册联表查询方法。
	 */
	public JoinSqlInjector() {
	}

	/**
	 * 使用自定义注入器的方法列表副本注册联表方法，避免修改原始列表。
	 * @param sqlInjector 自定义注入器，为 {@code null} 或非 {@link AbstractSqlInjector} 实例时使用默认方法
	 */
	public JoinSqlInjector(ISqlInjector sqlInjector) {
		super(withMutableMethods(sqlInjector));
	}

	private static ISqlInjector withMutableMethods(ISqlInjector sqlInjector) {
		if (!(sqlInjector instanceof AbstractSqlInjector delegate)) {
			return sqlInjector;
		}
		return new AbstractSqlInjector() {
			@Override
			public List<AbstractMethod> getMethodList(Configuration configuration, Class<?> mapperClass,
					TableInfo tableInfo) {
				return new ArrayList<>(delegate.getMethodList(configuration, mapperClass, tableInfo));
			}
		};
	}

}
