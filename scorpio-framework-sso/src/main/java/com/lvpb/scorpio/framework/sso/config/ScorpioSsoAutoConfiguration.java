package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.sso.SaSsoManager;
import cn.dev33.satoken.sso.config.SaSsoClientConfig;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.facade.AuthFacade;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.sso.core.SsoClientDataBridge;
import com.lvpb.scorpio.framework.sso.endpoint.SsoClientH5Endpoint;
import com.lvpb.scorpio.framework.sso.endpoint.SsoProtocolEndpoint;
import com.lvpb.scorpio.framework.sso.exception.SsoExceptionAdvice;
import com.lvpb.scorpio.framework.sso.exception.SsoReason;
import com.lvpb.scorpio.framework.sso.spi.SsoClientProvider;
import java.util.Objects;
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
 * sso 模块自动装配（21 号规格二——四组件分开关装配）
 *
 * <p><b>两层开关</b>：{@code scorpio.sso.enabled} 总开关（类级条件）+
 * {@code scorpio.sso.server.enabled} / {@code scorpio.sso.client.enabled}
 * 角色子开关（Bean 级条件——联邦形态可同开）。</p>
 *
 * <p><b>启动校验</b>（afterSingletonsInstantiated——晚于官方 SaSsoBeanInject
 * 配置注入，时序安全）：</p>
 * <ul>
 *   <li>SPI 红线：server.enabled 且无 {@link SsoClientProvider} → 启动失败；</li>
 *   <li>注册表装载：SPI 全量 → SaSsoServerConfig.clients；</li>
 *   <li>防循环接入（联邦约束）：server+client 同开且 server-url 指向自身 →
 *       启动失败（死循环推送）；</li>
 *   <li>互斥警示（06 号 v2）：oauth.enabled + client.enabled → WARN
 *       （运行时 authorization_code 精确拦截归 oauth 端点）。</li>
 * </ul>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = "scorpio.sso", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioSsoProperties.class)
public class ScorpioSsoAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioSsoProperties properties;
    private final Environment environment;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties          配置面
     * @param environment         环境属性（oauth 互斥跨模块读——零类依赖）
     */
    public ScorpioSsoAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                       @NonNull ScorpioSsoProperties properties,
                                       @NonNull Environment environment) {
        this.applicationContext = applicationContext;
        this.properties = properties;
        this.environment = environment;
    }

    /**
     * SSO 异常转译 Advice（模块总开即生效——异常面完整性，SaSsoException
     * 不落 GlobalExceptionHandler 500 兜底）。
     *
     * @return Advice
     */
    @Bean
    @ConditionalOnMissingBean
    public SsoExceptionAdvice ssoExceptionAdvice() {
        return new SsoExceptionAdvice();
    }

    /**
     * 协议端点（总开即注册——角色分发在方法内按子开关判断）。
     *
     * @param properties 配置面
     * @return 端点
     */
    @Bean
    @ConditionalOnProperty(prefix = "scorpio.sso", name = "protocol-endpoint-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public SsoProtocolEndpoint ssoProtocolEndpoint(@NonNull ScorpioSsoProperties properties) {
        return new SsoProtocolEndpoint(properties);
    }

    /**
     * Server Strategy 桥（doLoginHandle 桥 AuthFacade + notLoginView JSON）。
     *
     * @param authFacadeProvider 登录门面 Provider
     * @return 配置器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.server", name = "enabled", havingValue = "true")
    public SaSsoServerStrategyConfigurer saSsoServerStrategyConfigurer(
            @NonNull ObjectProvider<AuthFacade> authFacadeProvider) {
        return new SaSsoServerStrategyConfigurer(authFacadeProvider);
    }

    /**
     * Client Strategy 桥（ticketResultHandle 接管登录——Session 预载 + centerToken + 权限）。
     *
     * @param authProviderProvider   AuthProvider（可空）
     * @param authPropertiesProvider auth 配置面（可空）
     * @return 配置器
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.client", name = "enabled", havingValue = "true")
    public SaSsoClientStrategyConfigurer saSsoClientStrategyConfigurer(
            @NonNull ObjectProvider<com.lvpb.scorpio.framework.auth.spi.user.AuthProvider> authProviderProvider,
            @NonNull ObjectProvider<com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties> authPropertiesProvider) {
        return new SaSsoClientStrategyConfigurer(authProviderProvider, authPropertiesProvider);
    }

    /**
     * 前后端分离 H5 三接口（随 client 开箱；可 {@code scorpio.sso.h5-endpoint-enabled=false} 关闭）。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.client", name = "enabled", havingValue = "true")
    @ConditionalOnProperty(prefix = "scorpio.sso", name = "h5-endpoint-enabled",
            havingValue = "true", matchIfMissing = true)
    public SsoClientH5Endpoint ssoClientH5Endpoint(
            @NonNull ObjectProvider<com.lvpb.scorpio.framework.auth.spi.user.AuthProvider> authProviderProvider,
            @NonNull ObjectProvider<com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties> authPropertiesProvider) {
        return new SsoClientH5Endpoint(authProviderProvider, authPropertiesProvider);
    }

    /**
     * SPI 注册表桥（server 开才装配——v1.2 双路线兼容：SPI 可选，
     * 缺失时回退官方 yml 注册路线；双空红线在 afterSingletons 判定）。
     *
     * @param clientProviderProvider 接入方 SPI Provider（可空）
     * @return 桥
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.server", name = "enabled", havingValue = "true")
    public SsoClientDataBridge ssoClientDataBridge(
            @NonNull ObjectProvider<SsoClientProvider> clientProviderProvider) {
        return new SsoClientDataBridge(clientProviderProvider.getIfAvailable());
    }

    /**
     * 启动校验：双路线装载 + 双空红线 + 防循环接入 + 客户端三模式契约 + 装配日志。
     */
    @Override
    public void afterSingletonsInstantiated() {
        boolean serverOn = properties.getServer().isEnabled();
        boolean clientOn = properties.getClient().isEnabled();

        // ① 注册表双路线装载（server 侧）+ 双空红线：
        //    SPI 未实现且官方 yml clients 也未配 → 认证中心零接入方（redirect 全拒）——防痪红线
        //    （时序：官方 SaSsoBeanInject @Autowired 已完成，clients Map 为 yml 绑定终态）
        if (serverOn) {
            SsoClientDataBridge bridge = applicationContext.getBean(SsoClientDataBridge.class);
            int registered = bridge.registerAll();
            if (!bridge.hasProvider()
                    && SaSsoManager.getServerConfig().getClients().isEmpty()) {
                throw new FrameworkException(SsoReason.SSO_CLIENT_PROVIDER_REQUIRED);
            }
            log.info("[scorpio] sso 接入方注册表装载完成: count={}, route={}",
                    registered, bridge.hasProvider() ? "SPI（DB 化）" : "官方 yml");
        }

        // ② 防循环接入（联邦形态：server-url 指向自身 → 推送/校验死循环）
        if (serverOn && clientOn) {
            checkLoopback();
        }

        // ③ 客户端三模式开箱契约（启动期失败，避免运行期「秘钥不可为空」）
        if (clientOn) {
            validateClientContract();
        }

        // ④ 装配自知日志（互斥警示归 oauth 侧单一出口——2026-11-01 边界审查收敛：
        //    拦截实现与 WARN 同模块，避免双头重复日志）
        boolean h5On = clientOn && properties.isH5EndpointEnabled();
        log.info("[scorpio] sso {} 已装配（Server {} | Client {} | H5 {} | /sso/*）",
                VersionUtils.resolveRevision(ScorpioSsoAutoConfiguration.class),
                serverOn ? "ON（认证中心）" : "OFF",
                clientOn ? "ON（被纳管）" : "OFF",
                h5On ? "ON（isLogin/getSsoAuthUrl/doLoginByTicket）" : "OFF");
    }

    /**
     * 模式三：is-http=true 须配 secret-key；模式二：同 Redis Dao，禁止纯内存。
     */
    private void validateClientContract() {
        SaSsoClientConfig cfg = SaSsoManager.getClientConfig();
        if (cfg == null) {
            throw new IllegalStateException(
                    "scorpio.sso.client.enabled=true 但 sa-token.sso-client 未注入——"
                            + "请配置 server-url / client / is-http 等中心参数");
        }
        if (StrUtil.isBlank(cfg.getServerUrl())) {
            throw new IllegalStateException(
                    "SSO Client 开箱契约：须配置 sa-token.sso-client.server-url（认证中心地址）");
        }
        if (Boolean.TRUE.equals(cfg.getIsHttp())) {
            if (StrUtil.isBlank(cfg.getSecretKey())) {
                throw new IllegalStateException(
                        "SSO 模式三（is-http=true）：须配置 sa-token.sso-client.secret-key，"
                                + "且与认证中心 sa-token.sso-server.secret-key 一致——"
                                + "否则运行期 checkTicket 会报「秘钥不可为空」");
            }
        } else {
            String dao = SaManager.getSaTokenDao().getClass().getName();
            if (dao.contains("SaTokenDaoDefault") || dao.contains("Memory")) {
                throw new IllegalStateException(
                        "SSO 模式二（is-http=false）：须与认证中心共享 Redis（显式引入 sa-token-redisson），"
                                + "当前 Dao=" + dao + " 无法跨应用校验 ticket");
            }
        }
    }

    /**
     * 防循环校验：client 的 server-url 不得指向自身（联邦死循环——
     * 本应用既是中心又是自己的纳管方，ticket 校验/推送无限自旋）。
     */
    private void checkLoopback() {
        String serverUrl = SaSsoManager.getClientConfig().getServerUrl();
        String localPort = environment.getProperty("server.port", "");
        if (StrUtil.isBlank(serverUrl)) {
            throw new IllegalStateException(
                    "联邦形态（sso-server + sso-client 同开）必须配置 sa-token.sso-client.server-url——"
                            + "缺失将无法回连认证中心");
        }
        // 指向自身判定：server-url 携带本应用端口且 host 为本机回环/本机名
        boolean pointsToSelf = serverUrl.contains(":" + localPort)
                && (serverUrl.contains("//localhost") || serverUrl.contains("//127.0.0.1")
                || Objects.equals(resolveLocalHost(), extractHost(serverUrl)));
        if (pointsToSelf) {
            throw new IllegalStateException(
                    "防循环接入约束：sso-client.server-url 指向本应用自身（" + serverUrl
                            + "）——联邦形态禁止自纳管（ticket 校验/推送将无限自旋）");
        }
    }

    /**
     * 提取 URL host 段（协议后首个 / 或结尾）。
     *
     * @param url 完整地址
     * @return host[:port]
     */
    private String extractHost(String url) {
        String noScheme = url.replaceFirst("^\\w+://", "");
        int slash = noScheme.indexOf('/');
        return slash == -1 ? noScheme : noScheme.substring(0, slash);
    }

    /**
     * 本机主机名（InetAddress——校验自指回环场景）。
     *
     * @return host；异常返回空串
     */
    private String resolveLocalHost() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "";
        }
    }
}
