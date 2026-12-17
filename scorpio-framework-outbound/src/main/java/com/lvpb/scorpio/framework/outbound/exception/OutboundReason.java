package com.lvpb.scorpio.framework.outbound.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * outbound 机制失败原因。策略拒绝与启动失败都走 {@code FrameworkException}。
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
    /** 目标明文 HTTP 未被场景与规则同时放行 */
    OUTBOUND_HTTP_FORBIDDEN("目标明文 HTTP 未被场景与规则同时放行"),
    /** 出站请求超过大小上限 */
    OUTBOUND_REQUEST_TOO_LARGE("出站请求超过大小上限"),
    /** 出站响应超过大小上限 */
    OUTBOUND_RESPONSE_TOO_LARGE("出站响应超过大小上限"),
    /** 出站请求头非法 */
    OUTBOUND_HEADER_REJECTED("出站请求头非法"),
    /** 出站方法不在允许清单内 */
    OUTBOUND_METHOD_REJECTED("出站方法仅允许 GET、HEAD、POST、PUT、PATCH、DELETE"),
    /** 出站并发已达隔离上限 */
    OUTBOUND_BULKHEAD_FULL("出站并发已达隔离上限"),
    /** 出站熔断中 */
    OUTBOUND_CIRCUIT_OPEN("出站熔断中——外部目标故障快速拒绝"),
    /** 出站调用失败（网络或 IO） */
    OUTBOUND_CALL_FAILED("出站调用失败"),
    /** 出站场景未注册 */
    OUTBOUND_SCENE_UNKNOWN("出站场景未注册"),
    /** 出站场景码冲突 */
    OUTBOUND_SCENE_DUPLICATE("出站场景码冲突"),
    /** 业务场景声明了私网上限 */
    OUTBOUND_SCENE_PRIVATE_CAP("业务场景不得声明私网上限——仅内置 JOB_RPC 与 FLOW_API"),
    /** 白名单规则非法 */
    OUTBOUND_RULE_INVALID("出站白名单规则非法"),
    /** 签名密钥无效（FPC1 无法解密） */
    OUTBOUND_SECRET_INVALID("出站签名密钥无效——FPC1 密文缺少解密服务或解密失败"),
    /**
     * strict/platform 没有任何策略源。
     * yml {@code scorpio.outbound.rules} 与 {@code OutboundWhitelistStore} 都算策略源。
     */
    OUTBOUND_STORE_REQUIRED(
            "strict/platform 档没有策略源——请配置 scorpio.outbound.rules 或实现 OutboundWhitelistStore");

    private final String message;

    OutboundReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块名。
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "outbound";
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
