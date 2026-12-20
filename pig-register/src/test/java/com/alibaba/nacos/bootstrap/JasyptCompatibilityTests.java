package com.alibaba.nacos.bootstrap;

import com.ulisesbocchio.jasyptspringbootstarter.JasyptSpringBootAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class JasyptCompatibilityTests {

	@Test
	void decryptsLegacyPropertiesWithoutCommonCore() {
		// 注册中心未引入 common-config.yml，旧密文使用 4.0.4 默认的 AES 算法。
		String encrypted = "ENC(hVDduusx++GmPRSH523KRxtEu7oGlTZRpYw0ujR2f3THErLYUbKiBDC//4NzCP6T)";
		new ApplicationContextRunner().withInitializer(new ConfigDataApplicationContextInitializer())
			.withConfiguration(AutoConfigurations.of(JasyptSpringBootAutoConfiguration.class))
			.withPropertyValues("jasypt.encryptor.password=test-only-password", "sample.property=" + encrypted)
			.run(context -> {
				assertThat(context).hasNotFailed();
				assertThat(context.getEnvironment().getProperty("sample.property")).isEqualTo("decrypted-value");
			});
	}

}
