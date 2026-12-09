package com.lvpb.scorpio.framework.oauth.config;

import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.oauth.endpoint.OauthEndpoints;
import com.lvpb.scorpio.framework.oauth.grant.PasswordGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.QrCodeGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.RefreshTokenGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.SmsCodeGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.SocialGrantHandler;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserInfoLoader;
import com.lvpb.scorpio.framework.oauth.strategy.OauthServerStrategy;
import com.lvpb.scorpio.framework.social.config.ScorpioSocialAutoConfiguration;
import com.lvpb.scorpio.framework.social.service.SocialLoginService;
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
 * <p>password / sms_code / qr_code / social / refresh_token 注册为 GrantTypeHandler，统一 {@code /oauth2/token}。
 * authorization_code 用官方默认；client_credentials 走 {@code /oauth2/client_token}。</p>
 *
 * @author lvpb
 * @since 2026-12-07
 */
@AutoConfiguration(after = ScorpioSocialAutoConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.oauth", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOauthProperties.class)
public class ScorpioOauthAutoConfiguration {

    @Bean
    @ConditionalOnBean(AuthSession.class)
    @ConditionalOnMissingBean
    public OauthSessionService oauthSessionService(AuthSession authSession) {
        return new OauthSessionService(authSession);
    }

    @Bean
    @ConditionalOnBean(OauthSessionService.class)
    @ConditionalOnMissingBean
    public OauthServerStrategy oauthServerStrategy(OauthSessionService oauthSessionService) {
        return new OauthServerStrategy(oauthSessionService);
    }

    @Bean
    @ConditionalOnMissingBean
    public OauthEndpoints oauthEndpoints(ObjectProvider<OauthUserInfoLoader> userInfoLoaders) {
        return new OauthEndpoints(userInfoLoaders);
    }

    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, OauthSessionService.class})
    @ConditionalOnMissingBean
    public PasswordGrantHandler passwordGrantHandler(
            OauthUserAuthenticator userAuthenticator, OauthSessionService oauthSessionService) {
        return new PasswordGrantHandler(userAuthenticator, oauthSessionService);
    }

    @Bean
    @ConditionalOnMissingBean
    public RefreshTokenGrantHandler refreshTokenGrantHandler() {
        return new RefreshTokenGrantHandler();
    }

    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, OauthSessionService.class})
    @ConditionalOnMissingBean
    public SmsCodeGrantHandler smsCodeGrantHandler(
            OauthUserAuthenticator userAuthenticator, OauthSessionService oauthSessionService) {
        return new SmsCodeGrantHandler(userAuthenticator, oauthSessionService);
    }

    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, OauthSessionService.class})
    @ConditionalOnMissingBean
    public QrCodeGrantHandler qrCodeGrantHandler(
            OauthUserAuthenticator userAuthenticator, OauthSessionService oauthSessionService) {
        return new QrCodeGrantHandler(userAuthenticator, oauthSessionService);
    }

    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, OauthSessionService.class})
    @ConditionalOnMissingBean
    public SocialGrantHandler socialGrantHandler(
            OauthUserAuthenticator userAuthenticator,
            OauthSessionService oauthSessionService,
            ObjectProvider<SocialLoginService> socialLoginService) {
        return new SocialGrantHandler(userAuthenticator, oauthSessionService, socialLoginService);
    }
}
