package com.lvpb.scorpio.framework.oauth.config;

import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.oauth.endpoint.OauthEndpoints;
import com.lvpb.scorpio.framework.oauth.grant.GrantLoginSupport;
import com.lvpb.scorpio.framework.oauth.grant.PasswordGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.QrCodeGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.SmsCodeGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.SocialGrantHandler;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserInfoLoader;
import com.lvpb.scorpio.framework.oauth.strategy.OauthServerStrategy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * OAuth 装配。客户端由业务 {@code SaOAuth2DataLoader} 提供。
 *
 * <p>password / sms_code / qr_code / social 均注册为 GrantTypeHandler，统一 {@code /oauth2/token}。
 * authorization_code / refresh_token 用官方默认；client_credentials 走 {@code /oauth2/client_token}。</p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "scorpio.oauth", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOauthProperties.class)
public class ScorpioOauthAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OauthServerStrategy oauthServerStrategy() {
        return new OauthServerStrategy();
    }

    @Bean
    @ConditionalOnMissingBean
    public OauthEndpoints oauthEndpoints(ObjectProvider<OauthUserInfoLoader> userInfoLoaders) {
        return new OauthEndpoints(userInfoLoaders);
    }

    @Bean
    @ConditionalOnBean(AuthSession.class)
    @ConditionalOnMissingBean
    public GrantLoginSupport grantLoginSupport(AuthSession authSession) {
        return new GrantLoginSupport(authSession);
    }

    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, GrantLoginSupport.class})
    @ConditionalOnMissingBean
    public PasswordGrantHandler passwordGrantHandler(
            OauthUserAuthenticator userAuthenticator, GrantLoginSupport grantLoginSupport) {
        return new PasswordGrantHandler(userAuthenticator, grantLoginSupport);
    }

    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, GrantLoginSupport.class})
    @ConditionalOnMissingBean
    public SmsCodeGrantHandler smsCodeGrantHandler(
            OauthUserAuthenticator userAuthenticator, GrantLoginSupport grantLoginSupport) {
        return new SmsCodeGrantHandler(userAuthenticator, grantLoginSupport);
    }

    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, GrantLoginSupport.class})
    @ConditionalOnMissingBean
    public QrCodeGrantHandler qrCodeGrantHandler(
            OauthUserAuthenticator userAuthenticator, GrantLoginSupport grantLoginSupport) {
        return new QrCodeGrantHandler(userAuthenticator, grantLoginSupport);
    }

    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, GrantLoginSupport.class})
    @ConditionalOnMissingBean
    public SocialGrantHandler socialGrantHandler(
            OauthUserAuthenticator userAuthenticator, GrantLoginSupport grantLoginSupport) {
        return new SocialGrantHandler(userAuthenticator, grantLoginSupport);
    }
}
