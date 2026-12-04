package com.lvpb.scorpio.framework.oauth.config;

import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2ProtocolEndpoint;
import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2ServerH5Endpoint;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * OAuth2 从零最小装配。
 *
 * <p>官方：
 * <a href="https://sa-token.com/oauth2/oauth2-server.html">oauth2-server</a> +
 * <a href="https://sa-token.com/oauth2/oauth2-h5.html">oauth2-h5</a>。</p>
 *
 * <p>客户端请配 {@code sa-token.oauth2-server.clients.*}（或运行期
 * {@code SaOAuth2ServerConfig#addClient}）。</p>
 *
 * @author lvpb
 * @since 2026-12-05
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "scorpio.oauth", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOauthProperties.class)
public class ScorpioOauthAutoConfiguration {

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
}
