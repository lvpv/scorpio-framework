package com.lvpb.scorpio.framework.sso.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * sso 模块配置面（21 号规格二——分开关装配，互不牵连）
 *
 * <p><b>两层开关</b>：{@code enabled} 总开关（模块启停——与 oauth
 * {@code scorpio.oauth.enabled} 同构）+ 角色子开关（server / client——
 * 联邦形态可同开，多级认证中心场景）。</p>
 *
 * <p><b>sa-token 原生前缀零透传</b>（官方 SaSsoBeanRegister 自动装配实证——
 * 1.46 webmvc-reactor-v2v3v4-common 经 @ConfigurationProperties 绑定 +
 * @Autowired 注入 SaSsoManager）：{@code sa-token.sso-server.*}
 * （mode/ticket-timeout/is-slo/allow-url/secret-key/is-check-sign/home-route…）
 * / {@code sa-token.sso-client.*}（server-url/auth-url/is-http/is-slo/
 * curr-sso-login/curr-sso-logout-call/secret-key…）业务直配——scorpio
 * 只承载开关与桥，协议细节零透传（同 oauth 纪律）。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties("scorpio.sso")
public class ScorpioSsoProperties {

    /**
     * 模块总开关（false=整模块停用：端点/桥/校验全不装配）
     */
    private boolean enabled = false;

    /**
     * 协议端点让渡开关（默认 true=框架内置 /sso/* 端点）。
     *
     * <p>让渡语义同 oauth 侧（2026-11-01 用户诉求：端点应可业务自定义）——
     * false 时内置端点不注册，业务自写 Controller 挂双 Processor.dister()
     * （聚合式）或拆分式精确方法（官方 custom-api 方式二）；配合官方
     * {@code SaSsoConsts.Api.*} 常量覆写可改组件内部路由路径。</p>
     */
    private boolean protocolEndpointEnabled = true;

    /**
     * SSO Server 侧（认证中心）
     */
    private Server server = new Server();

    /**
     * SSO Client 侧（被纳管子系统——联邦形态可与 server 同开）
     */
    private Client client = new Client();

    /**
     * SSO Server 配置（认证中心角色开关）。
     */
    @Data
    public static class Server {

        /**
         * SSO Server 开关（true=装配协议端点分发 + Strategy 桥 + SPI 注册表红线校验）
         */
        private boolean enabled = false;
    }

    /**
     * SSO Client 配置（被纳管角色开关）。
     */
    @Data
    public static class Client {

        /**
         * SSO Client 开关（true=装配 ticketResultHandle 桥 + 协议端点分发兜底）
         */
        private boolean enabled = false;
    }
}
