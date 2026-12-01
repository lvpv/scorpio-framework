package com.lvpb.scorpio.framework.outbound.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * outbound 机制失败原因（非对外 11 位码；协议拒绝归 CoreExceptionCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum OutboundReason implements FrameworkReason {

    /** 目标 URL 非法——仅支持规范化的 HTTP/HTTPS */
    OUTBOUND_URL_INVALID("目标 URL 非法——仅支持规范化的 HTTP/HTTPS"),
    /** 目标地址不在出站白名单中 */
    OUTBOUND_NOT_WHITELISTED("目标地址不在出站白名单中"),
    /** 目标主机解析到禁止访问的地址 */
    OUTBOUND_ADDRESS_BLOCKED("目标主机解析到禁止访问的地址"),
    /** 目标主机解析到未授权的私网地址 */
    OUTBOUND_PRIVATE_FORBIDDEN("目标主机解析到未授权的私网地址"),
    /** 目标明文 HTTP 未在白名单显式放行 */
    OUTBOUND_HTTP_FORBIDDEN("目标明文 HTTP 未在白名单显式放行"),
    /** 出站响应超过大小上限 */
    OUTBOUND_RESPONSE_TOO_LARGE("出站响应超过大小上限"),
    /** 出站并发已达隔离上限 */
    OUTBOUND_BULKHEAD_FULL("出站并发已达隔离上限"),
    /** 出站场景未注册 */
    OUTBOUND_SCENE_UNKNOWN("出站场景未注册"),
    /** 存在启用白名单控制的场景但无 OutboundWhitelistStore——请实现 Store 或关闭场景白名单控制 */
    OUTBOUND_STORE_REQUIRED("存在启用白名单控制的场景但无 OutboundWhitelistStore——请实现 Store 或关闭场景白名单控制");

    private final String message;

    OutboundReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "outbound";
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
