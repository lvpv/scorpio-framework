package com.lvpb.scorpio.framework.web.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.web.exception.GlobalExceptionHandler;
import com.lvpb.scorpio.framework.web.filter.TraceContextFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class WebAutoConfigurationContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class,
                    ScorpioWebAutoConfiguration.class));

    @Test
    void enabledByDefault() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(ScorpioWebProperties.class);
            assertThat(ctx).hasSingleBean(TraceContextFilter.class);
            assertThat(ctx).hasSingleBean(GlobalExceptionHandler.class);
        });
    }

    @Test
    void canDisable() {
        runner.withPropertyValues("scorpio.web.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(ScorpioWebProperties.class));
    }
}
