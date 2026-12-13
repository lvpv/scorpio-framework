package com.lvpb.scorpio.framework.auth.config;

import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.listener.SaTokenListener;
import cn.dev33.satoken.stp.StpInterface;
import com.lvpb.scorpio.framework.auth.apikey.ApiKeyDataConfiguration;
import com.lvpb.scorpio.framework.auth.listener.AuthTokenListener;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenConfigCustomizer;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenProductDefaults;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenSettingsManager;
import com.lvpb.scorpio.framework.auth.satoken.StpInterfaceImpl;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.spi.apikey.ApiKeyProvider;
import com.lvpb.scorpio.framework.auth.spi.satoken.AuthConfigProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.event.EventBus;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 会话核心：官方 {@link SaTokenConfig} 上的方式二合并 / Settings / StpInterface / AuthSession。
 *
 * <p>不再注册第二颗 {@code SaTokenConfig}；产品默认经 {@link SaTokenProductDefaults} 就地改
 * 官方 properties Bean。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ScorpioAuthProperties.class)
public class AuthCoreConfiguration {

    @Bean
    @ConditionalOnMissingBean(SaTokenProductDefaults.class)
    public SaTokenProductDefaults saTokenProductDefaults(Environment environment) {
        return new SaTokenProductDefaults(environment);
    }

    @Bean
    @ConditionalOnMissingBean
    public SaTokenSettingsManager saTokenSettingsManager(
            ObjectProvider<AuthConfigProvider> settingsProvider,
            ObjectProvider<SaTokenConfigCustomizer> customizers,
            ApplicationContext applicationContext,
            ScorpioAuthProperties authProperties,
            SaTokenConfig saTokenConfig) {
        return new SaTokenSettingsManager(
                settingsProvider, customizers, applicationContext, authProperties, saTokenConfig);
    }

    @Bean
    @ConditionalOnMissingBean(StpInterface.class)
    public StpInterfaceImpl stpInterfaceImpl(
            ObjectProvider<AuthProvider> authProvider,
            ScorpioAuthProperties properties) {
        return new StpInterfaceImpl(AuthProviders.requireUnique(authProvider), properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public AuthSession authSession(
            ObjectProvider<AuthProvider> authProvider,
            ObjectProvider<EventBus> eventBusProvider,
            ApplicationEventPublisher applicationEventPublisher,
            ScorpioAuthProperties properties,
            Environment environment) {
        boolean tenantSemantic = Boolean.parseBoolean(
                environment.getProperty("scorpio.tenant.multi-tenant", "false"));
        return new AuthSession(
                AuthProviders.requireUnique(authProvider),
                properties,
                tenantSemantic,
                eventBusProvider,
                applicationEventPublisher);
    }

    @Bean
    @ConditionalOnMissingBean(SaTokenListener.class)
    public AuthTokenListener authTokenListener(
            ObjectProvider<EventBus> eventBusProvider,
            ApplicationEventPublisher applicationEventPublisher,
            ObjectProvider<AuthProvider> authProvider) {
        return new AuthTokenListener(
                eventBusProvider, applicationEventPublisher, AuthProviders.requireUnique(authProvider));
    }

    @Bean
    @ConditionalOnBean(ApiKeyProvider.class)
    @ConditionalOnMissingBean
    public ApiKeyDataConfiguration scorpioApiKeyDataLoader(ApiKeyProvider apiKeyProvider) {
        return new ApiKeyDataConfiguration(apiKeyProvider);
    }
}
