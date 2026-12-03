package com.lvpb.scorpio.framework.oauth.config;

import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.oauth.core.ClientDataLoaderBridge;
import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2ProtocolEndpoint;
import com.lvpb.scorpio.framework.oauth.endpoint.OAuth2UserinfoEndpoint;
import com.lvpb.scorpio.framework.oauth.exception.OAuthReason;
import com.lvpb.scorpio.framework.oauth.grant.ScorpioPasswordGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.SmsCodeGrantHandler;
import com.lvpb.scorpio.framework.oauth.grant.SocialGrantHandler;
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
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

/**
 * oauth 模块自动装配（18 号规格）
 *
 * <p><b>纯化</b>（06 号裁决 3——2026-11-01 SSO 分家）：oauth = 用户委托授权协议门
 * （OAuth2-Server 单组件依赖）；SSO 桥/配置面已迁 scorpio-framework-sso 独立模块
 * （信任边界内会话传播 ≠ 跨边界委托授权）。</p>
 *
 * <p><b>装配缺口修复</b>（2026-11-01 P0——example-auth-oauth 点火前对照发现）：
 * OAuth2ProtocolEndpoint 与 SaOAuth2StrategyConfigurer 此前类存在但无任何注册点
 * ——{@code /oauth2/*} 协议面实际不生效（单元测试盲区）。本装配显式注册两者。</p>
 *
 * <p><b>互斥修正 v2</b>（06 号裁决——替代 17 号硬约束的粗粒度互斥）：
 * {@code scorpio.oauth.enabled=true} + {@code scorpio.sso.client.enabled=true}
 * → 启动 WARN（不再硬报错——password/sms_code/client_credentials 在纳管态合法）；
 * authorization_code 浏览器登录环节真冲突 → {@code OAuth2ProtocolEndpoint}
 * 运行时精确拦截（SSO_MANAGED_GRANT_BLOCKED）。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.oauth", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioOauthProperties.class)
public class ScorpioOauthAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final Environment environment;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param environment        环境属性（sso-client 互斥跨模块读——零类依赖）
     */
    public ScorpioOauthAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                         @NonNull Environment environment) {
        this.applicationContext = applicationContext;
        this.environment = environment;
    }

    /**
     * OAuth2 协议端点（P0 修复注册——/oauth2/* → SaOAuth2ServerProcessor.dister()；
     * 让渡开关：protocol-endpoint-enabled=false 时业务自写端点——官方 custom-api 双方式）。
     *
     * @param env 环境属性（纳管态运行时拦截标记）
     * @return 端点
     */
    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth", name = "protocol-endpoint-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public OAuth2ProtocolEndpoint oAuth2ProtocolEndpoint(@NonNull Environment env) {
        return new OAuth2ProtocolEndpoint(env);
    }

    /**
     * userinfo 资源端点（Sa-Token 1.46 无内置；H5/OIDC 默认 {@code /oauth2/userinfo}）。
     *
     * @param authProviderProvider 用户 SPI
     * @return 端点
     */
    @Bean
    @ConditionalOnProperty(prefix = "scorpio.oauth", name = "protocol-endpoint-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public OAuth2UserinfoEndpoint oAuth2UserinfoEndpoint(
            @NonNull ObjectProvider<AuthProvider> authProviderProvider) {
        return new OAuth2UserinfoEndpoint(authProviderProvider.getIfAvailable());
    }

    /**
     * Strategy 三回调桥（P0 修复注册——授权码模式可运行前提：
     * doLoginHandle/notLoginView/confirmView，业务可 @ConditionalOnMissingBean 定制）。
     *
     * @param authFacadeProvider 登录门面 Provider（可空——纯 oauth 无 auth 引擎时降级提示）
     * @return 配置器
     */
    @Bean
    @ConditionalOnMissingBean
    public SaOAuth2StrategyConfigurer saOAuth2StrategyConfigurer(
            @NonNull ObjectProvider<AuthFacade> authFacadeProvider,
            @NonNull ObjectProvider<AuthClientProvider> clientProviderProvider) {
        return new SaOAuth2StrategyConfigurer(authFacadeProvider, clientProviderProvider);
    }

    /**
     * 授权码浏览器流：Cookie → Bearer Header。
     *
     * @return 过滤器
     */
    @Bean
    @ConditionalOnMissingBean
    public OauthBrowserTokenFilter oauthBrowserTokenFilter() {
        return new OauthBrowserTokenFilter();
    }

    /**
     * Client 桥（SaOAuth2DataLoader→AuthClientProvider——六桥之一；
     * v1.3 双路线兼容：SPI 可空——缺失时 Bridge 回退官方 config.clients（yml 路线））。
     *
     * @param clientProviderProvider 客户端 SPI Provider（可空）
     * @return 桥
     */
    @Bean
    @ConditionalOnMissingBean(cn.dev33.satoken.oauth2.data.loader.SaOAuth2DataLoader.class)
    public ClientDataLoaderBridge clientDataLoaderBridge(
            @NonNull ObjectProvider<AuthClientProvider> clientProviderProvider) {
        return new ClientDataLoaderBridge(clientProviderProvider.getIfAvailable());
    }

    /**
     * 密码 Grant 重写（统一校验收敛 v1.5：经 AuthFacade.authenticateOnly 与 NATIVE
     * 同策略同码值+审计钩子；trusted 护栏在 ClientConfig；v1.3：SPI 可空——yml
     * 路线 password grant fail-closed 恒拒 CLIENT_NOT_TRUSTED）。
     *
     * @param authFacade             登录门面（统一校验通道）
     * @param clientProviderProvider 客户端 SPI Provider（可空）
     * @return 处理器
     */
    @Bean
    @ConditionalOnMissingBean(cn.dev33.satoken.oauth2.granttype.handler.PasswordGrantTypeHandler.class)
    public ScorpioPasswordGrantHandler scorpioPasswordGrantHandler(
            com.lvpb.scorpio.framework.auth.facade.AuthFacade authFacade,
            @NonNull ObjectProvider<AuthClientProvider> clientProviderProvider) {
        return new ScorpioPasswordGrantHandler(authFacade, clientProviderProvider.getIfAvailable());
    }

    /**
     * 短信验证码 Grant（统一校验收敛 v1.5：经 AuthFacade.authenticateOnly——验证码
     * 校验/用户查询与 NATIVE 短信登录同策略同码值+审计钩子）。
     *
     * @param authFacade 登录门面（统一校验通道——CaptchaStore 经策略层复用）
     * @return 处理器
     */
    @Bean
    @ConditionalOnMissingBean
    public SmsCodeGrantHandler smsCodeGrantHandler(com.lvpb.scorpio.framework.auth.facade.AuthFacade authFacade) {
        return new SmsCodeGrantHandler(authFacade);
    }

    /**
     * 社交登录 Grant（统一校验收敛 v1.5：绑定查询经 AuthFacade.authenticateOnly
     * 与 NATIVE 同策略同码值+审计钩子；allowPlatforms 平台白名单——v1.3：SPI 可空）。
     *
     * @param authFacade             登录门面（统一校验通道）
     * @param clientProviderProvider 客户端 SPI Provider（可空）
     * @return 处理器
     */
    /**
     * 扫码登录 Grant（2026-11-01 用户新增——grant_type=qr_code：CONFIRMED 票据
     * 换 token；票据消费经统一校验通道在 auth 策略层——与 NATIVE 同源）。
     *
     * @param authFacade 登录门面（统一校验通道）
     * @return 处理器
     */
    @Bean
    @ConditionalOnMissingBean
    public com.lvpb.scorpio.framework.oauth.grant.QrCodeGrantHandler qrCodeGrantHandler(
            com.lvpb.scorpio.framework.auth.facade.AuthFacade authFacade) {
        return new com.lvpb.scorpio.framework.oauth.grant.QrCodeGrantHandler(authFacade);
    }

    @Bean
    @ConditionalOnMissingBean
    public SocialGrantHandler socialGrantHandler(com.lvpb.scorpio.framework.auth.facade.AuthFacade authFacade,
            @NonNull ObjectProvider<AuthClientProvider> clientProviderProvider) {
        return new SocialGrantHandler(authFacade, clientProviderProvider.getIfAvailable());
    }

    /**
     * 凭证式 Grant（2026-11-01 实测补全——官方无内置 handler，缺则 grant_type
     * =client_credentials 恒抛 30126；产物走官方 generateClientToken 全链）。
     *
     * @return 处理器
     */
    @Bean
    @ConditionalOnMissingBean
    public com.lvpb.scorpio.framework.oauth.grant.ClientCredentialsGrantHandler clientCredentialsGrantHandler() {
        return new com.lvpb.scorpio.framework.oauth.grant.ClientCredentialsGrantHandler();
    }

    // SSO 桥已迁出（2026-11-01 用户裁决 3：SSO 独立模块 scorpio-framework-sso——
    // SsoConfigBridge/SsoServer/SsoClient 配置面一并迁移删除，oauth 纯化为委托授权门）
    // ApiKey 两 Bean 已迁出（2026-11-01 用户裁决：机器身份归 auth 身份引擎——
    // 装配见 ScorpioAuthAutoConfiguration）

    /**
     * OAuth2 协议异常转译 Advice（18 号 Q-O09——2026-11-01 实测补全：官方
     * SaOAuth2Exception 族此前无消费落 500 兑底；双码透传 data.oauthCode）。
     *
     * @return Advice
     */
    @Bean
    @ConditionalOnMissingBean
    public com.lvpb.scorpio.framework.oauth.exception.OAuthExceptionAdvice oAuthExceptionAdvice() {
        return new com.lvpb.scorpio.framework.oauth.exception.OAuthExceptionAdvice();
    }

    /**
     * 双路线红线校验（v1.3——双空才失败）+ 互斥警示 + 启动自知日志。
     */
    @Override
    public void afterSingletonsInstantiated() {
        // 双空红线：SPI 未实现且官方 yml clients 也未配 → OAuth2-Server 零 client（任何 grant 全拒）——防痪
        // （时序：官方 SaOAuth2BeanInject @Autowired 已完成，config.clients 为 yml 绑定终态）
        boolean spiPresent = applicationContext.getBeanNamesForType(AuthClientProvider.class).length > 0;
        if (!spiPresent && cn.dev33.satoken.oauth2.SaOAuth2Manager.getServerConfig().getClients().isEmpty()) {
            throw new FrameworkException(OAuthReason.CLIENT_PROVIDER_REQUIRED);
        }
        log.info("[scorpio] oauth client 注册路线: {}",
                spiPresent ? "SPI（DB 化——AuthClientProvider）" : "官方 yml（sa-token.oauth2-server.clients.*）");
        // 互斥修正 v2（06 号裁决）：启动硬报错 → WARN + authorization_code 运行时精确拦截
        boolean ssoClientOn = Boolean.parseBoolean(
                environment.getProperty("scorpio.sso.client.enabled", "false"));
        if (ssoClientOn) {
            log.warn("[scorpio] oauth.enabled=true 与 sso-client 同开（纳管态）——"
                    + "authorization_code 模式已在运行时精确拦截（SSO_MANAGED_GRANT_BLOCKED），"
                    + "password/sms_code/client_credentials 仍可用；"
                    + "如需授权码模式请从 client 的 allowGrantTypes 排除或关闭本应用 sso-client");
        }
        log.info("[scorpio] oauth {} 已装配（OAuth2-Server | /oauth2/* 协议端点 + Strategy 三回调）",
                VersionUtils.resolveRevision(ScorpioOauthAutoConfiguration.class));
    }
}
