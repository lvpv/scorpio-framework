package com.lvpb.scorpio.framework.outbound.constant;

/**
 * outbound 模块常量（key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class OutboundConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.outbound";

    /**
     * 白名单快照广播通道
     */
    public static final String REFRESH_CHANNEL = "scorpio:outbound:whitelist:refresh";

    /**
     * bulkhead 信号量 key 前缀（按 scene）
     */
    public static final String BULKHEAD_KEY_PREFIX = "scorpio:outbound:bulkhead:";

    /**
     * 熔断 key 前缀（按 scene——CircuitBreakerManager 消费）
     */
    public static final String CIRCUIT_BREAKER_KEY_PREFIX = "scorpio:outbound:cb:";

    /**
     * 平台租户 ID（PLATFORM 规则记账——CommonConstants 同值引用本地化）
     */
    public static final long PLATFORM_TENANT_ID = 1L;

    /**
     * 出站签名头四件（与 protection 验签面镜像——X-App-Id/X-Timestamp/X-Nonce/X-Signature）
     */
    public static final String HEADER_APP_ID = "X-App-Id";
    /**
     * 请求头：时间戳。
     */
    public static final String HEADER_TIMESTAMP = "X-Timestamp";
    /**
     * 请求头：随机串。
     */
    public static final String HEADER_NONCE = "X-Nonce";
    /**
     * 请求头：签名。
     */
    public static final String HEADER_SIGNATURE = "X-Signature";

    /**
     * 出站审计日志前缀
     */
    public static final String AUDIT_LOG_PREFIX = "[scorpio][outbound-audit]";

    private OutboundConstants() {
    }
}
