package com.lvpb.scorpio.framework.policy.constant;

/**
 * policy 模块常量（26 号规格——配置前缀/广播通道契约单一事实源）
 *
 * @author lvpb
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
     * Store 写入安全拦截的通配前缀（auth=DISABLE 不可通配——02 号安全红线）
     */
    public static final String WILDCARD_ROOT = "/**";

    /**
     * 二级通配前缀（同上红线）
     */
    public static final String WILDCARD_ROOT_SHORT = "/*";

    /**
     * 方法通配值（匹配任意 HTTP 方法——forge 坑①修复：matcher 特判非字面比较）
     */
    public static final String METHOD_ALL = "ALL";

    private PolicyConstants() {
    }
}
