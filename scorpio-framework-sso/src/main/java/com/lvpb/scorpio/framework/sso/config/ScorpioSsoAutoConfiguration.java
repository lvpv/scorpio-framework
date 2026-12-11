package com.lvpb.scorpio.framework.sso.config;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.sso.SaSsoManager;
import cn.dev33.satoken.sso.config.SaSsoClientConfig;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.session.AuthSession;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.sso.constant.SsoConstants;
import com.lvpb.scorpio.framework.sso.core.SsoClientContract;
import com.lvpb.scorpio.framework.sso.core.SsoClientDataBridge;
import com.lvpb.scorpio.framework.sso.endpoint.SsoClientH5Endpoint;
import com.lvpb.scorpio.framework.sso.endpoint.SsoProtocolEndpoint;
import com.lvpb.scorpio.framework.sso.exception.SsoExceptionAdvice;
import com.lvpb.scorpio.framework.sso.exception.SsoReason;
import com.lvpb.scorpio.framework.sso.sample.PermRefreshSsoMessageHandler;
import com.lvpb.scorpio.framework.sso.spi.SsoClientProvider;
import com.lvpb.scorpio.framework.sso.spi.SsoMessageHandler;
import java.util.List;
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
import org.springframework.core.env.Environment;

/**
 * sso 模块自动装配（四组件分开关）。
 *
 * <p><b>两层开关</b>：{@code scorpio.sso.enabled} 总开关 +
 * {@code scorpio.sso.server.enabled} / {@code scorpio.sso.client.enabled}
 * 角色子开关（联邦形态可同开）。</p>
 *
 * <p><b>启动校验</b>（afterSingletonsInstantiated——晚于官方 SaSsoBeanInject）：</p>
 * <ul>
 *   <li>注册表双路线：SPI 和/或官方 yml clients；双空 → 启动失败；</li>
 *   <li>防循环接入：server+client 同开且 server-url 指向自身 → 失败；</li>
 *   <li>客户端三模式契约：模式三须 secret-key；模式二禁止纯内存 Dao（见 {@link SsoClientContract}）。</li>
 *   <li>可选 {@link SsoMessageHandler} → {@link SsoMessageHandlerRegistrar}。</li>
 * </ul>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = "scorpio.sso", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(ScorpioSsoProperties.class)
public class ScorpioSsoAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioSsoProperties properties;
    private final Environment environment;

    public ScorpioSsoAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                       @NonNull ScorpioSsoProperties properties,
                                       @NonNull Environment environment) {
        this.applicationContext = applicationContext;
        this.properties = properties;
        this.environment = environment;
    }

    @Bean
    @ConditionalOnMissingBean
    public SsoExceptionAdvice ssoExceptionAdvice() {
        return new SsoExceptionAdvice();
    }

    @Bean
    @ConditionalOnProperty(prefix = "scorpio.sso", name = "protocol-endpoint-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean
    public SsoProtocolEndpoint ssoProtocolEndpoint(@NonNull ScorpioSsoProperties properties) {
        return new SsoProtocolEndpoint(properties);
    }

    /**
     * Server Strategy：notLoginView JSON + doLoginHandle 引导先业务登录（对齐 oauth，无 AuthFacade）。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.server", name = "enabled", havingValue = "true")
    public SaSsoServerStrategyConfigurer saSsoServerStrategyConfigurer() {
        return new SaSsoServerStrategyConfigurer();
    }

    /**
     * signout 闸门：接入方 {@code isSlo=false} 时不废中心会话（管理台不跟随注销）。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.server", name = "enabled", havingValue = "true")
    public SaSsoSignoutGateConfigurer saSsoSignoutGateConfigurer() {
        return new SaSsoSignoutGateConfigurer();
    }

    /**
     * 中心注销 → logoutCall 踢子系统（管理台 /identity/auth/logout 等触发 AuthUserLogoutEvent）。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.server", name = "enabled", havingValue = "true")
    public SaSsoServerCenterLogoutListener saSsoServerCenterLogoutListener() {
        return new SaSsoServerCenterLogoutListener();
    }

    /**
     * Client Strategy：ticketResultHandle → AuthSession 建本端会话。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.client", name = "enabled", havingValue = "true")
    public SaSsoClientStrategyConfigurer saSsoClientStrategyConfigurer(
            @NonNull ObjectProvider<AuthSession> authSessionProvider,
            @NonNull ObjectProvider<AuthProvider> authProviderProvider) {
        return new SaSsoClientStrategyConfigurer(authSessionProvider, authProviderProvider);
    }

    /**
     * Client 注销：推送中心后本端仅 logoutByTokenValue，避免共享 Redis 误清中心会话。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.client", name = "enabled", havingValue = "true")
    public SaSsoClientLogoutIsolateConfigurer saSsoClientLogoutIsolateConfigurer() {
        return new SaSsoClientLogoutIsolateConfigurer();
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
            @NonNull ObjectProvider<AuthSession> authSessionProvider,
            @NonNull ObjectProvider<AuthProvider> authProviderProvider) {
        return new SsoClientH5Endpoint(authSessionProvider, authProviderProvider);
    }

    /**
     * SPI 注册表桥（server 开才装配——SPI 可选，缺失回退官方 yml）。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso.server", name = "enabled", havingValue = "true")
    public SsoClientDataBridge ssoClientDataBridge(
            @NonNull ObjectProvider<SsoClientProvider> clientProviderProvider) {
        return new SsoClientDataBridge(clientProviderProvider.getIfAvailable());
    }

    /**
     * 业务自定义消息处理器注册（可选；官方 signout/logoutCall/checkTicket 禁止覆盖）。
     */
    @Bean
    @ConditionalOnMissingBean
    public SsoMessageHandlerRegistrar ssoMessageHandlerRegistrar(
            @NonNull ObjectProvider<SsoMessageHandler> handlers,
            @NonNull ScorpioSsoProperties properties) {
        List<SsoMessageHandler> list = handlers.orderedStream().toList();
        return new SsoMessageHandlerRegistrar(list, properties);
    }

    /**
     * 样例：{@code permRefresh} Client 处理器（可 {@code scorpio.sso.sample-handlers-enabled=false} 关闭）。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "scorpio.sso", name = "sample-handlers-enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnProperty(prefix = "scorpio.sso.client", name = "enabled", havingValue = "true")
    public PermRefreshSsoMessageHandler permRefreshSsoMessageHandler(
            @NonNull ObjectProvider<AuthSession> authSessionProvider) {
        return new PermRefreshSsoMessageHandler(authSessionProvider);
    }

    @Override
    public void afterSingletonsInstantiated() {
        boolean serverOn = properties.getServer().isEnabled();
        boolean clientOn = properties.getClient().isEnabled();

        if (serverOn) {
            SsoClientDataBridge bridge = applicationContext.getBean(SsoClientDataBridge.class);
            int registered = bridge.registerAll();
            if (!bridge.hasProvider()
                    && SaSsoManager.getServerConfig().getClients().isEmpty()) {
                throw new FrameworkException(SsoReason.SSO_CLIENT_PROVIDER_REQUIRED);
            }
            log.info("{} 接入方注册表装载完成: count={}, route={}",
                    SsoConstants.LOG_PREFIX, registered, bridge.hasProvider() ? "SPI" : "官方 yml");
        }

        if (serverOn && clientOn) {
            checkLoopback();
        }

        if (clientOn) {
            validateClientContract();
        }

        boolean h5On = clientOn && properties.isH5EndpointEnabled();
        log.info("{} 已装配（Server {} | Client {} | H5 {} | /sso/*）",
                SsoConstants.LOG_PREFIX,
                serverOn ? "ON" : "OFF",
                clientOn ? "ON" : "OFF",
                h5On ? "ON" : "OFF");
    }

    private void validateClientContract() {
        SaSsoClientConfig cfg = SaSsoManager.getClientConfig();
        if (cfg == null) {
            throw new IllegalStateException(
                    "scorpio.sso.client.enabled=true 但 sa-token.sso-client 未注入——"
                            + "请配置 server-url / client / is-http 等中心参数");
        }
        SsoClientContract.validateMode(cfg, SaManager.getSaTokenDao().getClass().getName());
    }

    private void checkLoopback() {
        String serverUrl = SaSsoManager.getClientConfig().getServerUrl();
        String localPort = environment.getProperty("server.port", "");
        if (StrUtil.isBlank(serverUrl)) {
            throw new IllegalStateException(
                    "联邦形态（sso-server + sso-client 同开）必须配置 sa-token.sso-client.server-url——"
                            + "缺失将无法回连认证中心");
        }
        boolean pointsToSelf = serverUrl.contains(":" + localPort)
                && (serverUrl.contains("//localhost") || serverUrl.contains("//127.0.0.1")
                || Objects.equals(resolveLocalHost(), extractHost(serverUrl)));
        if (pointsToSelf) {
            throw new IllegalStateException(
                    "防循环接入约束：sso-client.server-url 指向本应用自身（" + serverUrl
                            + "）——联邦形态禁止自纳管（ticket 校验/推送将无限自旋）");
        }
    }

    private String extractHost(String url) {
        String noScheme = url.replaceFirst("^\\w+://", "");
        int slash = noScheme.indexOf('/');
        return slash == -1 ? noScheme : noScheme.substring(0, slash);
    }

    private String resolveLocalHost() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "";
        }
    }
}
