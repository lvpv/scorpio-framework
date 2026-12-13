package com.lvpb.scorpio.framework.auth.satoken;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.context.SaTokenContextForThreadLocal;
import cn.dev33.satoken.context.mock.SaTokenContextMockUtil;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfig;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfigProvider;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 配置面契约：单实例、yml 合并、钉死/填空、SPI 热刷、autoRenew 活跃续签≠绝对续期。
 */
class SaTokenConfigMergeContractTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(
                    ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(MergeHarness.class);

    @AfterEach
    void tearDownSa() {
        try {
            if (StpUtil.isLogin()) {
                StpUtil.logout();
            }
        } catch (Exception ignored) {
            // 无会话
        }
    }

    @Test
    void singleOfficialConfigBean() {
        runner.run(ctx -> {
            assertEquals(1, ctx.getBeanNamesForType(SaTokenConfig.class).length);
            SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
            manager.install();
            assertEquals(ctx.getBean(SaTokenConfig.class), manager.activeConfig());
        });
    }

    @Test
    void authOnlyYmlAutoRenewAndCookieDomainApply() {
        runner.withPropertyValues(
                        "sa-token.auto-renew=true",
                        "sa-token.is-log=true",
                        "sa-token.cookie.domain=example.test")
                .run(ctx -> {
                    SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
                    manager.install();
                    SaTokenConfig config = manager.activeConfig();
                    assertTrue(config.getAutoRenew());
                    assertTrue(config.getIsLog());
                    assertEquals("example.test", config.getCookie().getDomain());
                });
    }

    @Test
    void noYmlUsesPinnedFillAndOfficialAutoRenew() {
        runner.run(ctx -> {
            SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
            manager.install();
            SaTokenConfig config = manager.activeConfig();
            assertEquals("Authorization", config.getTokenName());
            assertEquals("Bearer", config.getTokenPrefix());
            assertTrue(config.getIsReadHeader());
            assertFalse(config.getIsReadBody());
            assertFalse(config.getIsReadCookie());
            assertFalse(config.getIsConcurrent());
            assertTrue(config.getIsShare());
            assertTrue(config.getAutoRenew());
            assertFalse(Boolean.TRUE.equals(config.getDynamicActiveTimeout()));
            assertEquals(30 * 24 * 60 * 60L, config.getTimeout());
        });
    }

    @Test
    void fillYieldsToYmlButPinnedTokenNameWins() {
        runner.withPropertyValues(
                        "sa-token.is-read-cookie=true",
                        "sa-token.is-concurrent=true",
                        "sa-token.token-name=satoken")
                .run(ctx -> {
                    SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
                    manager.install();
                    SaTokenConfig config = manager.activeConfig();
                    assertTrue(config.getIsReadCookie());
                    assertTrue(config.getIsConcurrent());
                    assertEquals("Authorization", config.getTokenName());
                });
    }

    @Test
    void spiTimeoutBeatsYmlAndRefreshDoesNotTouchAutoRenewOrTokenName() {
        AtomicReference<AuthConfig> snapshot = new AtomicReference<>(new AuthConfig(
                "X-Auth",
                "Token",
                120L,
                null,
                null,
                null,
                null));
        runner.withPropertyValues("sa-token.timeout=999", "sa-token.auto-renew=true")
                .withBean(AuthConfigProvider.class, () -> snapshot::get)
                .run(ctx -> {
                    SaTokenSettingsManager manager = ctx.getBean(SaTokenSettingsManager.class);
                    manager.install();
                    SaTokenConfig config = manager.activeConfig();
                    assertEquals(120L, config.getTimeout());
                    assertEquals("X-Auth", config.getTokenName());
                    assertTrue(config.getAutoRenew());

                    snapshot.set(new AuthConfig(
                            "Y-Auth",
                            "Other",
                            200L,
                            null,
                            null,
                            null,
                            null));
                    manager.refresh();
                    assertEquals(200L, config.getTimeout());
                    assertEquals("X-Auth", config.getTokenName());
                    assertTrue(config.getAutoRenew());
                });
    }

    @Test
    void autoRenewUpdatesLastActiveButNotAbsoluteTimeout() {
        SaTokenConfig config = new SaTokenConfig();
        config.setTimeout(60);
        config.setActiveTimeout(30);
        config.setDynamicActiveTimeout(true);
        config.setAutoRenew(true);
        config.setIsReadCookie(false);
        SaManager.setConfig(config);
        SaManager.setSaTokenContext(new SaTokenContextForThreadLocal());

        SaTokenContextMockUtil.setMockContext(() -> {
            try {
                StpUtil.login(90001L);
                long before = StpUtil.getTokenTimeout();
                Thread.sleep(1500L);
                StpUtil.checkLogin();
                long after = StpUtil.getTokenTimeout();
                assertTrue(after < before, "绝对寿命应继续流逝");
                assertNotEquals(60L, after, "不应被拉回满额 timeout");
                StpUtil.checkActiveTimeout();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ScorpioAuthProperties.class)
    static class MergeHarness {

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
