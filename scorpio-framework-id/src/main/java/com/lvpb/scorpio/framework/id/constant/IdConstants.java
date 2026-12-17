package com.lvpb.scorpio.framework.id.constant;

/**
 * id 模块常量（key 空间与治理契约的单一事实源）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class IdConstants {

    /**
     * scorpio 自有配置前缀（极窄面——CosId 配置直用 cosid.* 原生前缀，
     * 本前缀只承载 MP 桥开关等 scorpio 特有治理项）
     */
    public static final String CONFIG_PREFIX = "scorpio.id";

    /**
     * 动态号段键前缀，形如 scorpio:seq:{tenantId}:{bizKey}。
     */
    public static final String SEQUENCE_KEY_PREFIX = "scorpio:seq:";

    /**
     * 默认号段命名空间。
     */
    public static final String NAMESPACE_DEFAULT = "scorpio";

    private IdConstants() {
    }
}