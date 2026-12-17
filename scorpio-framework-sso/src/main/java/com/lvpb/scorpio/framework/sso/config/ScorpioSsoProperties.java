package com.lvpb.scorpio.framework.sso.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * scorpio-framework-sso 配置面——<b>仅模块开箱开关</b>，禁止镜像 Sa-Token 协议字段。
 *
 * <h3>分层（零透传）</h3>
 * <ul>
 *   <li>{@code scorpio.sso.*}：是否装配本模块、角色（server/client）、端点挂载；</li>
 *   <li>{@code sa-token.sso-server.*} / {@code sa-token.sso-client.*}：ticket 超时、
 *       secret-key、is-http、server-url、client、allow-url…——官方前缀直配，本类不复写。</li>
 * </ul>
 *
 * <p>客户端开箱：{@code client.enabled=true} → ticketResultHandle +（默认）H5 三接口；
 * 业务只再写 {@code sa-token.sso-client} 中心参数即可。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties("scorpio.sso")
public class ScorpioSsoProperties {

    /** 模块总开关（false=整模块不装配） */
    private boolean enabled = false;

    /**
     * 是否挂载官方协议分发 {@code /sso/*}（Server: auth/signout…；Client: login/logout…）。
     * 默认 true；业务自建 Controller 调用 Processor 时可关。
     */
    private boolean protocolEndpointEnabled = true;

    /**
     * 是否挂载前后端分离 H5 门面（isLogin / getSsoAuthUrl / doLoginByTicket）。
     * 默认 true，且仅在 {@code client.enabled=true} 时生效；一体版重定向可关。
     */
    private boolean h5EndpointEnabled = true;

    /**
     * 是否装配内置业务消息样例（如 {@code permRefresh} Client 处理器）。
     * 默认 true；生产可关，或自行实现 {@code SsoMessageHandler}。
     */
    private boolean sampleHandlersEnabled = true;

    private Server server = new Server();

    private Client client = new Client();

    @Data
    public static class Server {
        /** true=认证中心角色（Strategy / SPI 注册表） */
        private boolean enabled = false;
    }

    @Data
    public static class Client {
        /** true=被纳管客户端角色（ticketResultHandle + 可选 H5） */
        private boolean enabled = false;
    }
}
