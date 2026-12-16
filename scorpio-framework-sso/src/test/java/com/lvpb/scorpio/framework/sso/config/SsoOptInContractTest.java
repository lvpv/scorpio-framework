package com.lvpb.scorpio.framework.sso.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SsoOptInContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    ScorpioSsoAutoConfiguration.class));

    @Test
    void disabledByDefault() {
        runner.run(ctx -> assertThat(ctx).doesNotHaveBean(ScorpioSsoProperties.class));
    }

    @Test
    void enabledLoadsProperties() {
        runner.withPropertyValues("scorpio.sso.enabled=true")
                .run(ctx -> assertThat(ctx).hasSingleBean(ScorpioSsoProperties.class));
    }
}
