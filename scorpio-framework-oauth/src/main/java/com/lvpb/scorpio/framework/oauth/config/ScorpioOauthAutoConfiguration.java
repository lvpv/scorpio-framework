package com.lvpb.scorpio.framework.oauth.config;

import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.config.SaOAuth2ServerConfig;
import cn.dev33.satoken.oauth2.data.generate.SaOAuth2DataGenerate;
import cn.dev33.satoken.oauth2.data.resolver.SaOAuth2DataResolver;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenConfigCustomizer;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.spi.path.ExcludePathContributor;
import com.lvpb.scorpio.framework.oauth.client.AssertionAwareDataResolver;
import com.lvpb.scorpio.framework.oauth.client.ClientAssertionAuthenticator;
import com.lvpb.scorpio.framework.oauth.constant.OauthConstants;
import com.lvpb.scorpio.framework.oauth.device.DeviceAuthorizationService;
import com.lvpb.scorpio.framework.oauth.endpoint.DeviceAuthorizationEndpoint;
import com.lvpb.scorpio.framework.oauth.endpoint.OauthEndpoints;
import com.lvpb.scorpio.framework.oauth.endpoint.OidcDiscoveryEndpoint;
import com.lvpb.scorpio.framework.oauth.grant.DeviceCodeAliasGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.DeviceCodeGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.PasswordGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.QrCodeGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.RefreshTokenGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.SmsCodeGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.SocialGrantHandler;
import com.lvpb.scorpio.framework.oauth.oidc.OidcDiscoveryService;
import com.lvpb.scorpio.framework.oauth.oidc.OidcKeyService;
import com.lvpb.scorpio.framework.oauth.oidc.ScorpioOidcScopeHandler;
import com.lvpb.scorpio.framework.oauth.pkce.OauthPkceService;
import com.lvpb.scorpio.framework.oauth.pkce.PkceDataGenerate;
import com.lvpb.scorpio.framework.oauth.session.OauthLogoutRefreshRevokeListener;
import com.lvpb.scorpio.framework.oauth.session.OauthSessionService;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserAuthenticator;
import com.lvpb.scorpio.framework.oauth.spi.OauthUserInfoLoader;
import com.lvpb.scorpio.framework.oauth.strategy.OauthServerStrategy;
import com.lvpb.scorpio.framework.social.config.ScorpioSocialAutoConfiguration;
import com.lvpb.scorpio.framework.social.service.SocialLoginService;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * OAuth 装配。客户端由业务 {@code SaOAuth2DataLoader} 提供。
 *
 * <p>password / sms_code / qr_code / social / refresh_token / device_code 注册为 GrantTypeHandler，
 * 统一 {@code /oauth2/token}。OIDC / PKCE / introspect / discovery / JWKS / private_key_jwt 由本模块增强。</p>
 *
 * @author lvpb
 * @since 2026-12-07
 */
@Slf4j
@AutoConfiguration(after = ScorpioSocialAutoConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.oauth", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOauthProperties.class)
public class ScorpioOauthAutoConfiguration {

    /**
     * 双票：强制 access 绝对寿命语义下 {@code autoRenew=false}（高于 yml）。
     */
    @Bean
    @ConditionalOnMissingBean(OauthAuthSettingsOverlay.class)
    public SaTokenConfigCustomizer oauthAuthSettingsOverlay() {
        return new OauthAuthSettingsOverlay();
    }

    @Bean
    @ConditionalOnBean(AuthSession.class)
    @ConditionalOnMissingBean
    public OauthSessionService oauthSessionService(AuthSession authSession) {
        return new OauthSessionService(authSession);
    }

    /**
     * 注销事件 → 吊销 refresh_token（子系统 isSlo 废中心后管理台不能靠 RT 续命）。
     */
    @Bean
    @ConditionalOnBean(OauthSessionService.class)
    @ConditionalOnMissingBean
    public OauthLogoutRefreshRevokeListener oauthLogoutRefreshRevokeListener(
            OauthSessionService oauthSessionService) {
        return new OauthLogoutRefreshRevokeListener(oauthSessionService);
    }

    @Bean
    @ConditionalOnBean(OauthSessionService.class)
    @ConditionalOnMissingBean
    public OauthServerStrategy oauthServerStrategy(OauthSessionService oauthSessionService) {
        return new OauthServerStrategy(oauthSessionService);
    }

    @Bean
    @ConditionalOnMissingBean
    public OauthPkceService oauthPkceService(ScorpioOauthProperties properties) {
        return new OauthPkceService(properties.getPkce());
    }

    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth.oidc", name = "enabled", matchIfMissing = true)
    @ConditionalOnMissingBean
    public OidcKeyService oidcKeyService(ScorpioOauthProperties properties) {
        return new OidcKeyService(properties.getOidc());
    }

    @Bean
    @ConditionalOnBean(OidcKeyService.class)
    @ConditionalOnMissingBean
    public OidcDiscoveryService oidcDiscoveryService(ScorpioOauthProperties properties) {
        return new OidcDiscoveryService(properties);
    }

    @Bean
    @ConditionalOnBean({OidcKeyService.class, OidcDiscoveryService.class})
    @ConditionalOnMissingBean
    public OidcDiscoveryEndpoint oidcDiscoveryEndpoint(
            OidcDiscoveryService discoveryService, OidcKeyService keyService) {
        return new OidcDiscoveryEndpoint(discoveryService, keyService);
    }

    @Bean
    @ConditionalOnBean(OidcKeyService.class)
    @ConditionalOnMissingBean(ScorpioOidcScopeHandler.class)
    public ScorpioOidcScopeHandler scorpioOidcScopeHandler(
            OidcKeyService keyService, ObjectProvider<OauthUserInfoLoader> userInfoLoaders) {
        return new ScorpioOidcScopeHandler(keyService, userInfoLoaders);
    }

    @Bean
    @ConditionalOnMissingBean
    public ClientAssertionAuthenticator clientAssertionAuthenticator() {
        return new ClientAssertionAuthenticator();
    }

    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth.device", name = "enabled", matchIfMissing = true)
    @ConditionalOnMissingBean
    public DeviceAuthorizationService deviceAuthorizationService(
            ScorpioOauthProperties properties,
            ObjectProvider<OidcDiscoveryService> discoveryServices) {
        return new DeviceAuthorizationService(properties.getDevice(), () -> {
            OidcDiscoveryService discovery = discoveryServices.getIfAvailable();
            if (discovery != null) {
                return discovery.resolveIssuer();
            }
            return StrUtil.blankToDefault(properties.getOidc().getIssuer(), "http://127.0.0.1");
        });
    }

    @Bean
    @ConditionalOnBean(DeviceAuthorizationService.class)
    @ConditionalOnMissingBean
    public DeviceAuthorizationEndpoint deviceAuthorizationEndpoint(
            DeviceAuthorizationService deviceAuthorizationService,
            ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators) {
        return new DeviceAuthorizationEndpoint(deviceAuthorizationService, assertionAuthenticators);
    }

    @Bean
    @ConditionalOnMissingBean
    public OauthEndpoints oauthEndpoints(
            ObjectProvider<OauthUserInfoLoader> userInfoLoaders,
            ObjectProvider<OauthPkceService> pkceServices,
            ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators) {
        return new OauthEndpoints(userInfoLoaders, pkceServices, assertionAuthenticators);
    }

    @Bean
    @ConditionalOnMissingBean(name = "oauthExcludePathContributor")
    public ExcludePathContributor oauthExcludePathContributor() {
        return new OauthExcludePathContributor();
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

    @Bean
    @ConditionalOnBean({
            DeviceAuthorizationService.class,
            OauthUserAuthenticator.class,
            OauthSessionService.class
    })
    @ConditionalOnMissingBean
    public DeviceCodeGrantHandler deviceCodeGrantHandler(
            DeviceAuthorizationService deviceAuthorizationService,
            OauthUserAuthenticator userAuthenticator,
            OauthSessionService oauthSessionService) {
        return new DeviceCodeGrantHandler(
                deviceAuthorizationService, userAuthenticator, oauthSessionService);
    }

    @Bean
    @ConditionalOnBean(DeviceCodeGrantHandler.class)
    @ConditionalOnMissingBean
    public DeviceCodeAliasGrantHandler deviceCodeAliasGrantHandler(
            DeviceCodeGrantHandler deviceCodeGrantHandler) {
        return new DeviceCodeAliasGrantHandler(deviceCodeGrantHandler);
    }

    /**
     * 启动后：注册 GrantHandler、包装 DataResolver（private_key_jwt）、OIDC / PKCE。
     */
    @Bean
    public SmartInitializingSingleton scorpioOauthPostInit(
            ScorpioOauthProperties properties,
            ObjectProvider<OauthPkceService> pkceServices,
            ObjectProvider<ScorpioOidcScopeHandler> oidcHandlers,
            ObjectProvider<OidcDiscoveryService> discoveryServices,
            List<SaOAuth2GrantTypeHandlerInterface> grantTypeHandlers) {
        return () -> {
            for (SaOAuth2GrantTypeHandlerInterface handler : grantTypeHandlers) {
                SaOAuth2Strategy.instance.registerGrantTypeHandler(handler);
            }
            SaOAuth2DataResolver currentResolver = SaOAuth2Manager.getDataResolver();
            if (!(currentResolver instanceof AssertionAwareDataResolver)) {
                SaOAuth2Manager.setDataResolver(new AssertionAwareDataResolver(currentResolver));
                log.info("[scorpio][oauth] DataResolver 已包装（private_key_jwt）");
            }

            SaOAuth2ServerConfig serverConfig = SaOAuth2Manager.getServerConfig();
            if (properties.getOidc().isEnabled()) {
                if (StrUtil.isNotBlank(properties.getOidc().getIssuer())) {
                    serverConfig.getOidc().setIss(properties.getOidc().getIssuer().trim());
                }
                serverConfig.getOidc().setIdTokenTimeout(properties.getOidc().getIdTokenTimeout());
                ScorpioOidcScopeHandler handler = oidcHandlers.getIfAvailable();
                if (handler != null) {
                    SaOAuth2Strategy.instance.registerScopeHandler(handler);
                    log.info("[scorpio][oauth][oidc] ScorpioOidcScopeHandler 已注册（RS256 id_token）");
                }
                OidcDiscoveryService discovery = discoveryServices.getIfAvailable();
                if (discovery != null) {
                    log.info("[scorpio][oauth][oidc] discovery={} jwks={}",
                            properties.getOidc().getDiscoveryPath(),
                            properties.getOidc().getJwksPath());
                }
            }
            if (properties.getDevice().isEnabled()) {
                log.info("[scorpio][oauth][device] device_authorization={}",
                        OauthConstants.Path.DEVICE_AUTHORIZATION);
            }
            OauthPkceService pkce = pkceServices.getIfAvailable();
            if (pkce != null && pkce.enabled()) {
                SaOAuth2DataGenerate current = SaOAuth2Manager.getDataGenerate();
                if (!(current instanceof PkceDataGenerate)) {
                    SaOAuth2Manager.setDataGenerate(new PkceDataGenerate(current, pkce));
                    log.info("[scorpio][oauth][pkce] DataGenerate 已包装（required={}）",
                            properties.getPkce().isRequired());
                }
            }
        };
    }
}
