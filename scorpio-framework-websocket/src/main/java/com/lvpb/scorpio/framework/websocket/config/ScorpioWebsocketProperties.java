package com.lvpb.scorpio.framework.websocket.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * WebSocket 配置。{@code enabled} 缺省 false，使用方需要显式打开。
 *
 * <p>写缓冲水位的单位是<b>字节</b>，对应 Netty {@code WriteBufferWaterMark}，不是排队条数。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@ConfigurationProperties(prefix = "scorpio.websocket")
public class ScorpioWebsocketProperties {

    /**
     * 模块总开关。缺省关闭，须显式 {@code scorpio.websocket.enabled=true}。
     */
    private boolean enabled = false;

    /**
     * 路由档位：auto、local、redis。缺省 auto。
     */
    private String router = "auto";

    /**
     * 监听地址。缺省 {@code 0.0.0.0}；只对本机开放时可改为 {@code 127.0.0.1}。
     */
    private String host = "0.0.0.0";

    /**
     * Netty 独立端口。缺省 18081。
     */
    private int port = 18081;

    /**
     * WebSocket 路径。缺省 /ws。
     */
    private String path = "/ws";

    /**
     * 允许的浏览器 Origin。空列表=不校验（原生客户端）。浏览器部署须显式填写。
     */
    private List<String> allowedOrigins = new ArrayList<>();

    /**
     * 首帧认证的绝对截止。连接建立后经过这段时间仍未 CONNECT 成功即关闭。缺省 5 秒。
     * 截止前的非 CONNECT 帧不延长这个时间。
     */
    private Duration authTimeout = Duration.ofSeconds(5);

    /**
     * 心跳间隔，写入 CONNECTED 帧。缺省 10 秒。
     */
    private Duration heartbeatInterval = Duration.ofSeconds(10);

    /**
     * 读空闲超时。也用作慢客户端持续不可写后的关闭等待。缺省 60 秒。
     */
    private Duration idleTimeout = Duration.ofSeconds(60);

    /**
     * 单帧上限（字节）。缺省 64KB。
     */
    private int maxFrameSize = 65536;

    /**
     * 每用户最大连接数。超出时关最旧的连接。缺省 5。0 表示不限制。
     */
    private int maxConnectionsPerUser = 5;

    /**
     * 每租户最大连接数。0 表示不限制。缺省不限制。
     */
    private int maxConnectionsPerTenant = 0;

    /**
     * 尚未认证的连接上限。超出立即关闭。缺省 1024。0 表示不限制。
     */
    private int maxUnauthenticatedConnections = 1024;

    /**
     * 每条连接最大订阅频道数。缺省 100。
     */
    private int maxChannelsPerSession = 100;

    /**
     * 出站写缓冲低水位（字节）。低于此值恢复读。缺省 32KB。
     */
    private int lowWaterMark = 32 * 1024;

    /**
     * 出站写缓冲高水位（字节）。达到后通道不可写并暂停读。缺省 64KB。必须大于等于低水位。
     */
    private int highWaterMark = 64 * 1024;

    /**
     * 入站限流。固定 1 秒桶，不是滑动窗口。
     */
    private RateLimit rateLimit = new RateLimit();

    /**
     * 解析路由档位。
     *
     * @return 档位
     */
    public WebsocketRouterMode routerMode() {
        return WebsocketRouterMode.parse(router);
    }

    /**
     * 每连接入站限流。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Data
    public static class RateLimit {

        /**
         * 每秒消息数上限。缺省 20。
         */
        private int messagesPerSecond = 20;

        /**
         * 每秒字节数上限。缺省 1MB。
         */
        private long bytesPerSecond = 1048576L;
    }
}
