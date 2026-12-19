package com.pig4cloud.pig.common.data;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.injector.AbstractMethod;
import com.baomidou.mybatisplus.core.injector.DefaultSqlInjector;
import com.baomidou.mybatisplus.core.injector.ISqlInjector;
import com.baomidou.mybatisplus.core.injector.methods.SelectList;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import com.github.yulichang.base.MPJBaseMapper;
import com.github.yulichang.injector.MPJSqlInjector;
import com.pig4cloud.pig.common.data.mybatis.JoinSqlInjector;
import com.pig4cloud.pig.common.data.mybatis.MybatisPlusConfiguration;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class JoinSqlInjectorConfigurationTests {

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
		.withConfiguration(AutoConfigurations.of(MybatisPlusConfiguration.class, MybatisPlusJoinAutoConfiguration.class))
		.withPropertyValues("mybatis-plus-join.banner=false")
		.withBean(DataSource.class, () -> mock(DataSource.class));

	@Test
	void usesMpjDefaultUnlessAnApplicationProvidesAPrimaryInjector() {
		runner.run(context -> {
			assertThat(context).hasSingleBean(ISqlInjector.class);
			assertThat(context.getBean(ISqlInjector.class)).isExactlyInstanceOf(MPJSqlInjector.class);
		});
		runner.withUserConfiguration(PrimaryConfig.class).run(context -> {
			assertThat(context).hasSingleBean(ISqlInjector.class);
			assertThat(context.getBean(ISqlInjector.class)).isExactlyInstanceOf(ReadOnlyInjector.class);
		});
	}

	@Test
	void registersCustomAndJoinMethodsFromAReadOnlyList() {
		runner.withBean(ISqlInjector.class, ReadOnlyInjector::new).run(context -> {
			ISqlInjector injector = context.getBean(ISqlInjector.class);
			assertThat(injector).isInstanceOf(JoinSqlInjector.class);
			MybatisConfiguration configuration = new MybatisConfiguration();
			GlobalConfig config = new GlobalConfig();
			config.setDbConfig(new GlobalConfig.DbConfig());
			config.setSqlInjector(injector);
			GlobalConfigUtils.setGlobalConfig(configuration, config);
			configuration.addMapper(TestMapper.class);

			String namespace = TestMapper.class.getName() + ".";
			assertThat(configuration.getMappedStatementNames()).contains(namespace + "customList",
					namespace + "selectById", namespace + "selectJoinPage", namespace + "selectJoinList");
		});
	}

	@org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
	static class PrimaryConfig {

		@Bean
		@Primary
		ISqlInjector primaryInjector() {
			return new ReadOnlyInjector();
		}

	}

	static class ReadOnlyInjector extends DefaultSqlInjector {

		@Override
		public List<AbstractMethod> getMethodList(Configuration configuration, Class<?> mapperClass,
				TableInfo tableInfo) {
			List<AbstractMethod> methods = new ArrayList<>(super.getMethodList(configuration, mapperClass, tableInfo));
			methods.add(new CustomList());
			return List.copyOf(methods);
		}

	}

	static class CustomList extends SelectList {

		CustomList() {
			super("customList");
		}

	}

	interface TestMapper extends MPJBaseMapper<TestEntity> {

	}

	static class TestEntity {

		@TableId
		private Long id;

	}

}
