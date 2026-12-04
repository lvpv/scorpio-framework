package com.lvpb.scorpio.framework.oauth.config;

import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.oauth.core.ClientDataLoaderBridge;
import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2ProtocolEndpoint;
import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2ServerH5Endpoint;
import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2UserinfoEndpoint;
import com.lvpb.scorpio.framework.oauth.exception.OAuthExceptionAdvice;
import com.lvpb.scorpio.framework.oauth.exception.OAuthReason;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * OAuth2 最小装配：协议端点 + H5 getRedirectUri + 会话互通。
 *
 * <p>官方前后端分离：
 * <a href="https://sa-token.com/oauth2/oauth2-h5.html">oauth2-h5</a>。</p>
 *
 * @author lvpb
 * @since 2026-12-05
 */
@Slf4j
@RequiredArgsConstructor
@AutoConfiguration
@ConditionalOnProperty(prefix = "scorpio.oauth", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOauthProperties.class)
public class ScorpioOauthAutoConfiguration implements SmartInitializingSingleton {

    private final @NonNull ApplicationContext applicationContext;
    private final @NonNull Environment environment;

    @Bean
    @ConditionalOnMissingBean(cn.dev33.satoken.oauth2.data.loader.SaOAuth2DataLoader.class)
    public ClientDataLoaderBridge clientDataLoaderBridge(
            @NonNull ObjectProvider<AuthClientProvider> clientProviderProvider) {
        return new ClientDataLoaderBridge(clientProviderProvider.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public SaOAuth2StrategyConfigurer saOAuth2StrategyConfigurer() {
        return new SaOAuth2StrategyConfigurer();
    }

    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth", name = "protocol-endpoint-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public OAuth2ProtocolEndpoint oAuth2ProtocolEndpoint(@NonNull Environment env) {
        return new OAuth2ProtocolEndpoint(env);
    }

    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth", name = "protocol-endpoint-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public OAuth2ServerH5Endpoint oAuth2ServerH5Endpoint() {
        return new OAuth2ServerH5Endpoint();
    }

    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth", name = "protocol-endpoint-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public OAuth2UserinfoEndpoint oAuth2UserinfoEndpoint(
            @NonNull ObjectProvider<AuthProvider> authProviderProvider) {
        return new OAuth2UserinfoEndpoint(authProviderProvider.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public OauthBrowserTokenFilter oauthBrowserTokenFilter() {
        return new OauthBrowserTokenFilter();
    }

    @Bean
    @ConditionalOnMissingBean
    public OAuthExceptionAdvice oAuthExceptionAdvice() {
        return new OAuthExceptionAdvice();
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean spiPresent = applicationContext.getBeanNamesForType(AuthClientProvider.class).length > 0;
        if (!spiPresent && cn.dev33.satoken.oauth2.SaOAuth2Manager.getServerConfig().getClients().isEmpty()) {
            throw new FrameworkException(OAuthReason.CLIENT_PROVIDER_REQUIRED);
        }
        log.info("[scorpio][oauth] client={}",
                spiPresent ? "AuthClientProvider SPI" : "sa-token.oauth2-server.clients.*");

        if (Boolean.parseBoolean(environment.getProperty("scorpio.sso.client.enabled", "false"))) {
            log.warn("[scorpio][oauth] 与 sso.client 同开：authorization_code 可能被纳管拦截");
        }
        log.info("[scorpio][oauth] 已装配（H5 getRedirectUri + 协议端点 + 会话互通）");
    }
}
