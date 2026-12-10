package com.pig4cloud.pig.common.data.mybatis;

import com.baomidou.mybatisplus.core.injector.AbstractMethod;
import com.baomidou.mybatisplus.core.injector.DefaultSqlInjector;
import com.baomidou.mybatisplus.core.injector.ISqlInjector;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.github.yulichang.base.JoinMapper;
import com.github.yulichang.injector.MPJSqlInjector;
import com.github.yulichang.method.DeleteJoin;
import com.github.yulichang.method.SelectJoinCount;
import com.github.yulichang.method.SelectJoinList;
import com.github.yulichang.method.SelectJoinOne;
import com.github.yulichang.method.SelectJoinPage;
import com.github.yulichang.method.SqlMethod;
import com.github.yulichang.method.UpdateJoin;
import com.github.yulichang.method.UpdateJoinAndNull;
import com.github.yulichang.method.mp.Delete;
import com.github.yulichang.method.mp.SelectCount;
import com.github.yulichang.method.mp.SelectList;
import com.github.yulichang.method.mp.SelectMaps;
import com.github.yulichang.method.mp.SelectObjs;
import com.github.yulichang.method.mp.Update;
import org.apache.ibatis.session.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 复用 MPJ 1.5.9 的联表方法和 Mapper 注册逻辑，跳过 MyBatis-Plus 3.5.19 已移除的三种查询实现。
 * <p>
 * 支持包装应用自定义的 {@link ISqlInjector}，在保留其自定义方法与同名覆盖的前提下补充 MPJ 联表能力。
 */
public class JoinSqlInjector extends MPJSqlInjector {

	/**
	 * 构造基于默认 MyBatis-Plus 注入方法的联表 SQL 注入器。
	 */
	public JoinSqlInjector() {
	}

	/**
	 * 构造包装自定义 SQL 注入器的联表 SQL 注入器。
	 *
	 * @param sqlInjector 应用自定义的 SQL 注入器；为 {@code null} 或非 {@code AbstractSqlInjector} 实现时回退为默认注入方法
	 */
	public JoinSqlInjector(ISqlInjector sqlInjector) {
		super(sqlInjector);
	}

	/**
	 * 构建当前 Mapper 的 SQL 注入方法列表，替换 MPJ 覆盖的默认方法并按简单类名去重追加联表方法。
	 *
	 * @param configuration MyBatis 全局配置
	 * @param mapperClass   当前解析的 Mapper 接口类型
	 * @param tableInfo     实体对应的表元信息
	 * @return 合并去重后的 SQL 注入方法列表
	 */
	@Override
	public List<AbstractMethod> getMethodList(Configuration configuration, Class<?> mapperClass, TableInfo tableInfo) {
		List<AbstractMethod> methods = new ArrayList<>(Objects.nonNull(getSqlInjector())
				? getSqlInjector().getMethodList(configuration, mapperClass, tableInfo)
				: new DefaultSqlInjector().getMethodList(configuration, mapperClass, tableInfo));
		List<AbstractMethod> wrappers = List.of(new Delete(), new Update(), new SelectCount(), new SelectMaps(),
				new SelectObjs(), new SelectList());
		methods.removeIf(method -> wrappers.stream()
				.anyMatch(wrapper -> wrapper.getClass().getSuperclass() == method.getClass()));
		List<AbstractMethod> additions = new ArrayList<>(wrappers);
		if (JoinMapper.class.isAssignableFrom(mapperClass)) {
			additions.addAll(List.of(new DeleteJoin(SqlMethod.DELETE_JOIN.getMethod()),
					new UpdateJoin(SqlMethod.UPDATE_JOIN.getMethod()),
					new UpdateJoinAndNull(SqlMethod.UPDATE_JOIN_AND_NULL.getMethod()),
					new SelectJoinCount(SqlMethod.SELECT_JOIN_COUNT.getMethod()),
					new SelectJoinOne(SqlMethod.SELECT_JOIN_ONE.getMethod()),
					new SelectJoinList(SqlMethod.SELECT_JOIN_LIST.getMethod()),
					new SelectJoinPage(SqlMethod.SELECT_JOIN_PAGE.getMethod())));
		}
		for (AbstractMethod addition : additions) {
			if (methods.stream()
					.noneMatch(method -> method.getClass().getSimpleName().equals(addition.getClass().getSimpleName()))) {
				methods.add(addition);
			}
		}
		return methods;
	}

}
