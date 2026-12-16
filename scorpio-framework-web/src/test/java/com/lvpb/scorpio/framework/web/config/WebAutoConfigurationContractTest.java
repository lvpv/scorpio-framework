package com.lvpb.scorpio.framework.web.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.web.exception.GlobalExceptionHandler;
import com.lvpb.scorpio.framework.web.filter.ExceptionTranslationFilter;
import com.lvpb.scorpio.framework.web.filter.TraceContextFilter;
import com.lvpb.scorpio.framework.web.security.RequestBodyLimitFilter;
import com.lvpb.scorpio.framework.web.security.SecurityHeaderFilter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.filter.CorsFilter;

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
            assertThat(ctx).hasSingleBean(ExceptionTranslationFilter.class);
            assertThat(ctx).hasSingleBean(GlobalExceptionHandler.class);
            assertThat(ctx).hasSingleBean(SecurityHeaderFilter.class);
            assertThat(ctx).hasSingleBean(RequestBodyLimitFilter.class);
            assertThat(ctx).doesNotHaveBean(CorsFilter.class);
        });
    }

    @Test
    void canDisable() {
        runner.withPropertyValues("scorpio.web.enabled=false")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(ScorpioWebProperties.class));
    }

    @Test
    void securityHeadersCanDisable() {
        runner.withPropertyValues("scorpio.web.security-headers.enabled=false")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(TraceContextFilter.class);
                    assertThat(ctx).doesNotHaveBean(SecurityHeaderFilter.class);
                });
    }

    @Test
    void corsOnlyWhenExplicitlyEnabled() {
        runner.withPropertyValues(
                        "scorpio.web.cors.enabled=true",
                        "scorpio.web.cors.allowed-origin-patterns=https://*.example.com")
                .run(ctx -> assertThat(ctx).hasSingleBean(CorsFilter.class));
    }
}
