package com.lvpb.scorpio.framework.oauth.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.context.SaTokenContextForThreadLocal;
import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenConfigCustomizer;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenProductDefaults;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenSettingsManager;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfig;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfigProvider;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * oauth 覆盖契约：autoRenew 强制 false；SPI timeout 仍生效；禁用 overlay 不盖。
 */
class OauthAuthSettingsOverlayContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(Harness.class);

    @AfterEach
    void tearDownSa() {
        try {
            if (StpUtil.isLogin()) {
                StpUtil.logout();
            }
        } catch (Exception ignored) {
            // ignore
        }
    }

    @Test
    void oauthForcesAutoRenewFalseEvenWhenYmlTrue() {
        runner.withPropertyValues("sa-token.auto-renew=true", "test.oauth-overlay=true").run(ctx -> {
            SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
            manager.install();
            assertFalse(manager.activeConfig().getAutoRenew());
        });
    }

    @Test
    void spiTimeoutStillAppliesAndRefreshKeepsAutoRenewFalse() {
        AtomicReference<AuthConfig> snapshot = new AtomicReference<>(
                new AuthConfig(null, null, 120L, null, null, null, null));
        runner.withPropertyValues(
                        "sa-token.auto-renew=true",
                        "sa-token.timeout=999",
                        "test.oauth-overlay=true")
                .withBean(AuthConfigProvider.class, () -> snapshot::get)
                .run(ctx -> {
                    SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
                    manager.install();
                    assertEquals(120L, manager.activeConfig().getTimeout());
                    assertFalse(manager.activeConfig().getAutoRenew());

                    snapshot.set(new AuthConfig(null, null, 200L, null, null, null, null));
                    manager.refresh();
                    assertEquals(200L, manager.activeConfig().getTimeout());
                    assertFalse(manager.activeConfig().getAutoRenew());
                });
    }

    @Test
    void withoutOauthOverlayYmlAutoRenewRemainsTrue() {
        runner.withPropertyValues("sa-token.auto-renew=true", "test.oauth-overlay=false").run(ctx -> {
            SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
            manager.install();
            assertTrue(manager.activeConfig().getAutoRenew());
        });
    }

    @Test
    void oauthOpenDoesNotRenewLastActiveOnCheckLogin() {
        runner.withPropertyValues("sa-token.auto-renew=true", "test.oauth-overlay=true").run(ctx -> {
            SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
            manager.install();
            SaTokenConfig config = manager.activeConfig();
            config.setTimeout(60);
            config.setActiveTimeout(30);
            config.setDynamicActiveTimeout(true);
            assertFalse(config.getAutoRenew());
            SaManager.setConfig(config);
            SaManager.setSaTokenContext(new SaTokenContextForThreadLocal());

            SaTokenContextMockUtil.setMockContext(() -> {
                try {
                    StpUtil.login(90002L);
                    long activeBefore = StpUtil.getTokenActiveTimeout();
                    Thread.sleep(1200L);
                    StpUtil.checkLogin();
                    long activeAfter = StpUtil.getTokenActiveTimeout();
                    assertTrue(activeAfter < activeBefore || activeAfter <= 29,
                            "oauth 下 checkLogin 不应续活跃窗口");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            });
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ScorpioAuthProperties.class)
    static class Harness {

        @Bean
        @ConfigurationProperties(prefix = "sa-token")
        SaTokenConfig saTokenConfig() {
            return new SaTokenConfig();
        }

        @Bean
        SaTokenProductDefaults saTokenProductDefaults(Environment environment) {
            return new SaTokenProductDefaults(environment);
        }

        @Bean
        @ConditionalOnProperty(name = "test.oauth-overlay", havingValue = "true")
        SaTokenConfigCustomizer oauthAuthSettingsOverlay() {
            return new OauthAuthSettingsOverlay();
        }

        @Bean
        SaTokenSettingsManager saTokenSettingsManager(
                org.springframework.beans.factory.ObjectProvider<AuthConfigProvider> provider,
                org.springframework.beans.factory.ObjectProvider<SaTokenConfigCustomizer> customizers,
                org.springframework.context.ApplicationContext applicationContext,
                ScorpioAuthProperties authProperties,
                SaTokenConfig saTokenConfig) {
            return new SaTokenSettingsManager(
                    provider, customizers, applicationContext, authProperties, saTokenConfig);
        }
    }
}
