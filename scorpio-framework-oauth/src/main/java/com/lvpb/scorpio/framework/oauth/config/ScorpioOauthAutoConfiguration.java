package com.lvpb.scorpio.framework.oauth.config;

import cn.dev33.satoken.oauth2.SaOAuth2Manager;
import cn.dev33.satoken.oauth2.config.SaOAuth2ServerConfig;
import cn.dev33.satoken.oauth2.data.generate.SaOAuth2DataGenerate;
import cn.dev33.satoken.oauth2.data.resolver.SaOAuth2DataResolver;
import cn.dev33.satoken.oauth2.granttype.handler.SaOAuth2GrantTypeHandlerInterface;
import cn.dev33.satoken.oauth2.strategy.SaOAuth2Strategy;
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
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.util.StringUtils;

/**
 * OAuth2/OIDC 授权服务器自动装配。
 *
 * @author lvpb
 * @since 2026-12-07
 */
@Slf4j
@AutoConfiguration(afterName = "com.lvpb.scorpio.framework.social.config.ScorpioSocialAutoConfiguration")
@ConditionalOnProperty(prefix = "scorpio.oauth", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOauthProperties.class)
public class ScorpioOauthAutoConfiguration {

    /**
     * 双票：强制 access 绝对寿命语义下 {@code autoRenew=false}（高于 yml）。
     *
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean(OauthAuthSettingsOverlay.class)
    public SaTokenConfigCustomizer oauthAuthSettingsOverlay() {
        return new OauthAuthSettingsOverlay();
    }

    /**
     * 装配该 Bean。
     *
     * @param authSession 认证会话
     * @return 结果
     */
    @Bean
    @ConditionalOnBean(AuthSession.class)
    @ConditionalOnMissingBean
    public OauthSessionService oauthSessionService(AuthSession authSession) {
        return new OauthSessionService(authSession);
    }

    /**
     * 注销事件 → 吊销 refresh_token（子系统 isSlo 废中心后管理台不能靠 RT 续命）。
     *
     * @param oauthSessionService OAuth会话服务
     * @return 结果
     */
    @Bean
    @ConditionalOnBean(OauthSessionService.class)
    @ConditionalOnMissingBean
    public OauthLogoutRefreshRevokeListener oauthLogoutRefreshRevokeListener(
            OauthSessionService oauthSessionService) {
        return new OauthLogoutRefreshRevokeListener(oauthSessionService);
    }

    /**
     * 装配该 Bean。
     *
     * @param oauthSessionService OAuth会话服务
     * @return 结果
     */
    @Bean
    @ConditionalOnBean(OauthSessionService.class)
    @ConditionalOnMissingBean
    public OauthServerStrategy oauthServerStrategy(OauthSessionService oauthSessionService) {
        return new OauthServerStrategy(oauthSessionService);
    }

    /**
     * 装配该 Bean。
     *
     * @param properties 配置
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean
    public OauthPkceService oauthPkceService(ScorpioOauthProperties properties) {
        return new OauthPkceService(properties.getPkce());
    }

    /**
     * 装配该 Bean。
     *
     * @param properties 配置
     * @return 结果
     */
    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth.oidc", name = "enabled", matchIfMissing = true)
    @ConditionalOnMissingBean
    public OidcKeyService oidcKeyService(ScorpioOauthProperties properties) {
        return new OidcKeyService(properties.getOidc());
    }

    /**
     * 装配该 Bean。
     *
     * @param properties 配置
     * @return 结果
     */
    @Bean
    @ConditionalOnBean(OidcKeyService.class)
    @ConditionalOnMissingBean
    public OidcDiscoveryService oidcDiscoveryService(ScorpioOauthProperties properties) {
        return new OidcDiscoveryService(properties);
    }

    /**
     * 装配该 Bean。
     *
     * @param discoveryService 发现服务
     * @param keyService 键服务
     * @return 结果
     */
    @Bean
    @ConditionalOnBean({OidcKeyService.class, OidcDiscoveryService.class})
    @ConditionalOnMissingBean
    public OidcDiscoveryEndpoint oidcDiscoveryEndpoint(
            OidcDiscoveryService discoveryService, OidcKeyService keyService) {
        return new OidcDiscoveryEndpoint(discoveryService, keyService);
    }

    /**
     * 装配该 Bean。
     *
     * @param keyService 键服务
     * @param userInfoLoaders 用户信息加载器
     * @return 结果
     */
    @Bean
    @ConditionalOnBean(OidcKeyService.class)
    @ConditionalOnMissingBean(ScorpioOidcScopeHandler.class)
    public ScorpioOidcScopeHandler scorpioOidcScopeHandler(
            OidcKeyService keyService, ObjectProvider<OauthUserInfoLoader> userInfoLoaders) {
        return new ScorpioOidcScopeHandler(keyService, userInfoLoaders);
    }

    /**
     * 装配该 Bean。
     *
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean
    public ClientAssertionAuthenticator clientAssertionAuthenticator() {
        return new ClientAssertionAuthenticator();
    }

    /**
     * 装配该 Bean。
     *
     * @param properties 配置
     * @param discoveryServices 发现服务
     * @return 结果
     */
    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth.device", name = "enabled", matchIfMissing = true)
    @ConditionalOnMissingBean
    public DeviceAuthorizationService deviceAuthorizationService(
            ScorpioOauthProperties properties,
            ObjectProvider<OidcDiscoveryService> discoveryServices) {
        return new DeviceAuthorizationService(properties.getDevice(), () -> {
            OidcDiscoveryService discovery = discoveryServices.getIfAvailable();
            if (Objects.nonNull(discovery)) {
                return discovery.resolveIssuer();
            }
            return (!StringUtils.hasText(properties.getOidc().getIssuer()) ? "http://127.0.0.1" : properties.getOidc().getIssuer());
        });
    }

    /**
     * 装配该 Bean。
     *
     * @param deviceAuthorizationService 设备授权服务
     * @param assertionAuthenticators 断言认证器
     * @return 结果
     */
    @Bean
    @ConditionalOnBean(DeviceAuthorizationService.class)
    @ConditionalOnMissingBean
    public DeviceAuthorizationEndpoint deviceAuthorizationEndpoint(
            DeviceAuthorizationService deviceAuthorizationService,
            ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators) {
        return new DeviceAuthorizationEndpoint(deviceAuthorizationService, assertionAuthenticators);
    }

    /**
     * 装配该 Bean。
     *
     * @param userInfoLoaders 用户信息加载器
     * @param pkceServices PKCE服务
     * @param assertionAuthenticators 断言认证器
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean
    public OauthEndpoints oauthEndpoints(
            ObjectProvider<OauthUserInfoLoader> userInfoLoaders,
            ObjectProvider<OauthPkceService> pkceServices,
            ObjectProvider<ClientAssertionAuthenticator> assertionAuthenticators) {
        return new OauthEndpoints(userInfoLoaders, pkceServices, assertionAuthenticators);
    }

    /**
     * 装配该 Bean。
     *
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean(name = "oauthExcludePathContributor")
    public ExcludePathContributor oauthExcludePathContributor() {
        return new OauthExcludePathContributor();
    }

    /**
     * 装配该 Bean。
     *
     * @param userAuthenticator 用户认证器
     * @param oauthSessionService OAuth会话服务
     * @return 结果
     */
    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, OauthSessionService.class})
    @ConditionalOnMissingBean
    public PasswordGrantHandler passwordGrantHandler(
            OauthUserAuthenticator userAuthenticator, OauthSessionService oauthSessionService) {
        return new PasswordGrantHandler(userAuthenticator, oauthSessionService);
    }

    /**
     * 装配该 Bean。
     *
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean
    public RefreshTokenGrantHandler refreshTokenGrantHandler() {
        return new RefreshTokenGrantHandler();
    }

    /**
     * 装配该 Bean。
     *
     * @param userAuthenticator 用户认证器
     * @param oauthSessionService OAuth会话服务
     * @return 结果
     */
    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, OauthSessionService.class})
    @ConditionalOnMissingBean
    public SmsCodeGrantHandler smsCodeGrantHandler(
            OauthUserAuthenticator userAuthenticator, OauthSessionService oauthSessionService) {
        return new SmsCodeGrantHandler(userAuthenticator, oauthSessionService);
    }

    /**
     * 装配该 Bean。
     *
     * @param userAuthenticator 用户认证器
     * @param oauthSessionService OAuth会话服务
     * @return 结果
     */
    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, OauthSessionService.class})
    @ConditionalOnMissingBean
    public QrCodeGrantHandler qrCodeGrantHandler(
            OauthUserAuthenticator userAuthenticator, OauthSessionService oauthSessionService) {
        return new QrCodeGrantHandler(userAuthenticator, oauthSessionService);
    }

    /**
     * 装配该 Bean。
     *
     * @param userAuthenticator 用户认证器
     * @param oauthSessionService OAuth会话服务
     * @param applicationContext 应用上下文
     * @return 结果
     */
    @Bean
    @ConditionalOnBean({OauthUserAuthenticator.class, OauthSessionService.class})
    @ConditionalOnMissingBean
    public SocialGrantHandler socialGrantHandler(
            OauthUserAuthenticator userAuthenticator,
            OauthSessionService oauthSessionService,
            ApplicationContext applicationContext) {
        return new SocialGrantHandler(userAuthenticator, oauthSessionService, applicationContext);
    }

    /**
     * 装配该 Bean。
     *
     * @param deviceAuthorizationService 设备授权服务
     * @param userAuthenticator 用户认证器
     * @param oauthSessionService OAuth会话服务
     * @return 结果
     */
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

    /**
     * 启动后：注册 GrantHandler、包装 DataResolver（private_key_jwt）、OIDC / PKCE。
     *
     * @param properties 配置
     * @param pkceServices PKCE服务
     * @param oidcHandlers OIDC 范围处理器
     * @param discoveryServices 发现服务
     * @param grantTypeHandlers 授权类型处理器
     * @return 结果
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
                if ((StringUtils.hasText(properties.getOidc().getIssuer()))) {
                    serverConfig.getOidc().setIss(properties.getOidc().getIssuer().trim());
                }
                serverConfig.getOidc().setIdTokenTimeout(properties.getOidc().getIdTokenTimeout());
                ScorpioOidcScopeHandler handler = oidcHandlers.getIfAvailable();
                if (Objects.nonNull(handler)) {
                    SaOAuth2Strategy.instance.registerScopeHandler(handler);
                    log.info("[scorpio][oauth][oidc] ScorpioOidcScopeHandler 已注册（RS256 id_token）");
                }
                OidcDiscoveryService discovery = discoveryServices.getIfAvailable();
                if (Objects.nonNull(discovery)) {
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
            if (Objects.nonNull(pkce) && pkce.enabled()) {
                SaOAuth2DataGenerate current = SaOAuth2Manager.getDataGenerate();
                if (!(current instanceof PkceDataGenerate)) {
                    SaOAuth2Manager.setDataGenerate(new PkceDataGenerate(current, pkce));
                    log.info("[scorpio][oauth][pkce] DataGenerate 已包装（challenge/verifier 必填）");
                }
            }
        };
    }
}
