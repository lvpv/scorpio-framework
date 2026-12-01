package com.lvpb.scorpio.framework.websocket.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * websocket 配置面（36 号 Q2/Q5/Q9——Server/Router/RateLimit 三段）。
 *
 * <p><b>数值语义</b>（对照卡 5.11/5.16）：四限数值是连接治理的缺省锚——
 * 心跳 10s/空闲 60s/每用户 5 连接/单帧 64KB/每连接 20 条每秒/出站水位
 * 1000·200。</p>
 *
 * @author lvpb
 */
@Data
@ConfigurationProperties(prefix = "scorpio.websocket")
public class ScorpioWebsocketProperties {

    /**
     * 模块总开关。L3 能力，缺省关闭，须显式 {@code scorpio.websocket.enabled=true}。
     */
    private boolean enabled = false;

    /**
     * Netty 独立端口（36 号 Q2——MVC 18080 不动；缺省 18081）
     */
    private int port = 18081;

    /**
     * WebSocket 路径（缺省 /ws——生产经 Nginx 代理到本端口）
     */
    private String path = "/ws";

    /**
     * 首帧认证窗口（36 号 Q5——建立连接后必须在此窗口内发 CONNECT；缺省 5s）
     */
    private Duration authTimeout = Duration.ofSeconds(5);

    /**
     * 心跳间隔（36 号 Q9——客户端 PING/服务端 PONG；缺省 10s；
     * 心跳期顺带查 Token 有效性[Q8 第一层]）
     */
    private Duration heartbeatInterval = Duration.ofSeconds(10);

    /**
     * 空闲超时（无任何读事件即断开；缺省 60s）
     */
    private Duration idleTimeout = Duration.ofSeconds(60);

    /**
     * 单帧上限（字节；缺省 64KB）
     */
    private int maxFrameSize = 65536;

    /**
     * 每用户最大连接数（超出关最旧——挤占语义；缺省 5）
     */
    private int maxConnectionsPerUser = 5;

    /**
     * 每租户最大连接数（0=不限；缺省不限）
     */
    private int maxConnectionsPerTenant = 0;

    /**
     * 每 session 最大订阅频道数（缺省 100）
     */
    private int maxChannelsPerSession = 100;

    /**
     * 出站队列高水位（超过则暂停读+标记慢客户端；缺省 1000）
     */
    private int highWaterMark = 1000;

    /**
     * 出站队列低水位（回落至此恢复读；缺省 200）
     */
    private int lowWaterMark = 200;

    /**
     * 限流段（36 号 Q9）
     */
    private RateLimit rateLimit = new RateLimit();

    /**
     * 限流配置（每连接维度）。
     */
    @Data
    public static class RateLimit {

        /**
         * 每秒消息数上限（缺省 20）
         */
        private int messagesPerSecond = 20;

        /**
         * 每秒字节数上限（缺省 1MB）
         */
        private long bytesPerSecond = 1048576L;
    }
}
