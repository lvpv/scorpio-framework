package com.lvpb.scorpio.framework.websocket.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * websocket 机制失败原因（非对外 11 位码；协议拒绝归 CoreExceptionCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum WebsocketReason implements FrameworkReason {

    /** WebSocket 模块未启用 */
    WEBSOCKET_NOT_ENABLED("WebSocket 模块未启用"),
    /** 连接认证超时 */
    WEBSOCKET_AUTH_TIMEOUT("连接认证超时"),
    /** 连接认证失败 */
    WEBSOCKET_AUTH_FAILED("连接认证失败"),
    /** WebSocket 需要 RealtimeAuthenticator 实现——请引入 scorpio-framework-auth 或自行注册认证器 Bean */
    WEBSOCKET_AUTHENTICATOR_REQUIRED("WebSocket 需要 RealtimeAuthenticator 实现——请引入 scorpio-framework-auth 或自行注册认证器 Bean"),
    /** 频道订阅被拒绝 */
    WEBSOCKET_CHANNEL_DENIED("频道订阅被拒绝"),
    /** 消息帧超过大小限制 */
    WEBSOCKET_FRAME_TOO_LARGE("消息帧超过大小限制"),
    /** 消息速率超过限制 */
    WEBSOCKET_RATE_LIMITED("消息速率超过限制"),
    /** 连接数超过上限 */
    WEBSOCKET_CONNECTION_LIMIT("连接数超过上限"),
    /** 消息类型未注册 */
    WEBSOCKET_TYPE_NOT_REGISTERED("消息类型未注册"),
    /** 协议帧解析失败 */
    WEBSOCKET_PROTOCOL_INVALID("协议帧解析失败");

    private final String message;

    WebsocketReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "websocket";
    }

    @Override
    public String reason() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
