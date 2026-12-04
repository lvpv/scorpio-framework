package com.lvpb.scorpio.framework.oauth.config;

import com.lvpb.scorpio.framework.oauth.core.ClientDataLoaderBridge;
import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2ProtocolEndpoint;
import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2ServerH5Endpoint;
import com.lvpb.scorpio.framework.oauth.spi.AuthClientProvider;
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

/**
 * OAuth2 最小装配：协议分发 + H5 getRedirectUri + 会话互通 + 客户端 SPI。
 *
 * @author lvpb
 * @since 2026-12-05
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = "scorpio.oauth", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOauthProperties.class)
public class ScorpioOauthAutoConfiguration implements SmartInitializingSingleton {

    private final @NonNull ApplicationContext applicationContext;

    public ScorpioOauthAutoConfiguration(@NonNull ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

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
    @ConditionalOnMissingBean
    public OAuth2ProtocolEndpoint oAuth2ProtocolEndpoint() {
        return new OAuth2ProtocolEndpoint();
    }

    @Bean
    @ConditionalOnMissingBean
    public OAuth2ServerH5Endpoint oAuth2ServerH5Endpoint() {
        return new OAuth2ServerH5Endpoint();
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean spi = applicationContext.getBeanNamesForType(AuthClientProvider.class).length > 0;
        boolean yml = !cn.dev33.satoken.oauth2.SaOAuth2Manager.getServerConfig().getClients().isEmpty();
        if (!spi && !yml) {
            log.warn("[scorpio][oauth] 无 AuthClientProvider 且无 sa-token.oauth2-server.clients——请至少配置其一");
        } else {
            log.info("[scorpio][oauth] 客户端数据源={}", spi ? "AuthClientProvider SPI" : "yml clients");
        }
    }
}
