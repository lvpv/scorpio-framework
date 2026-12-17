package com.lvpb.scorpio.framework.websocket.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * websocket 机制失败原因。模块内失败只抛 {@code FrameworkException(WebsocketReason)}。
 * 发给客户端的 ERROR 帧把 {@link #reason()} 放在 type，可读说明放在 errorMessage。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum WebsocketReason implements FrameworkReason {

    /** 模块未启用 */
    WEBSOCKET_NOT_ENABLED("WebSocket 模块未启用"),
    /** 连接认证超时 */
    WEBSOCKET_AUTH_TIMEOUT("连接认证超时"),
    /** 连接认证失败 */
    WEBSOCKET_AUTH_FAILED("连接认证失败"),
    /** 会话尚未完成 CONNECT */
    WEBSOCKET_NOT_AUTHENTICATED("会话未认证"),
    /** 需要 RealtimeAuthenticator；服务器不启动，推送调用失败 */
    WEBSOCKET_AUTHENTICATOR_REQUIRED("WebSocket 需要 RealtimeAuthenticator 实现"),
    /** 频道订阅或客户端发布被拒绝 */
    WEBSOCKET_CHANNEL_DENIED("频道被拒绝"),
    /** 消息帧超过大小限制 */
    WEBSOCKET_FRAME_TOO_LARGE("消息帧超过大小限制"),
    /** 消息速率超过限制 */
    WEBSOCKET_RATE_LIMITED("消息速率超过限制"),
    /** 连接数或订阅数超过上限 */
    WEBSOCKET_CONNECTION_LIMIT("连接数超过上限"),
    /** 消息类型未注册 */
    WEBSOCKET_TYPE_NOT_REGISTERED("消息类型未注册"),
    /** auth.* 仅服务端可发 */
    WEBSOCKET_TYPE_RESERVED("消息类型保留给服务端"),
    /** 协议帧解析失败或操作不允许 */
    WEBSOCKET_PROTOCOL_INVALID("协议帧无效"),
    /** router=redis 但没有 RedissonClient */
    WEBSOCKET_REDIS_CLIENT_REQUIRED("Redis 路由需要 RedissonClient"),
    /** 配置不合法 */
    WEBSOCKET_CONFIG_INVALID("WebSocket 配置无效");

    private final String message;

    WebsocketReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块名。
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "websocket";
    }

    /**
     * 返回原因码。
     *
     * @return 文本
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 返回默认说明。
     *
     * @return 文本
     */
    @Override
    public String message() {
        return message;
    }
}
