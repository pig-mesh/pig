package com.pig4cloud.pig.common.datasource.config;

import com.pig4cloud.pig.common.core.config.ImmutableConfiguration;
import com.ulisesbocchio.jasyptspringbootstarter.JasyptSpringBootAutoConfiguration;
import org.jasypt.encryption.StringEncryptor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class JasyptCompatibilityTests {

	@Test
	void decryptsLegacyDatasourcePasswordsAndEncryptedProperties() {
		// 用 4.0.4 和原 common-config.yml 生成，避免新版本自加自解掩盖兼容问题。
		String ciphertext = "o6g8f0TO2RdzI9a2yN6gd1Ol4ER+uIDC";
		String encrypted = "ENC(" + ciphertext + ")";
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(ImmutableConfiguration.class, JasyptSpringBootAutoConfiguration.class))
			.withPropertyValues("jasypt.encryptor.password=test-only-password", "sample.property=" + encrypted)
			.withInitializer(context -> context.getEnvironment().getPropertySources().replace("systemEnvironment",
					new SystemEnvironmentPropertySource("systemEnvironment",
							Map.of("SAMPLE_ENVIRONMENT", encrypted, "SAMPLE_REFERENCE", "${sample.property}"))))
			.run(context -> {
				assertThat(context).hasNotFailed();
				assertThat(context.getBean(StringEncryptor.class).decrypt(ciphertext)).isEqualTo("decrypted-value");
				assertThat(context.getEnvironment().getProperty("sample.property")).isEqualTo("decrypted-value");
				assertThat(context.getEnvironment().getProperty("sample.reference")).isEqualTo("decrypted-value");
				assertThat(Binder.get(context.getEnvironment()).bind("sample.environment", String.class).get())
					.isEqualTo("decrypted-value");
			});
	}

}
