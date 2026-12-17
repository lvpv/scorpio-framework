package com.lvpb.scorpio.framework.policy.constant;

/**
 * 策略模块常量。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class PolicyConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.policy";

    /**
     * 快照跨实例广播通道名（cache RTopic——无 Redis 时无广播单实例模式）
     */
    public static final String REFRESH_CHANNEL = "scorpio:policy:refresh";

    /**
     * 禁止关闭认证的通配前缀。
     */
    public static final String WILDCARD_ROOT = "/**";

    /**
     * 同样禁止关闭认证的短通配。
     */
    public static final String WILDCARD_ROOT_SHORT = "/*";

    /**
     * 方法通配值（匹配任意 HTTP 方法）
     */
    public static final String METHOD_ALL = "ALL";

    private PolicyConstants() {
    }
}