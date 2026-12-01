package com.lvpb.scorpio.framework.id.constant;

/**
 * id 模块常量（37 号修订版——key 空间与治理契约的单一事实源）。
 *
 * @author lvpb
 */
public final class IdConstants {

    /**
     * scorpio 自有配置前缀（极窄面——CosId 配置直用 cosid.* 原生前缀，
     * 本前缀只承载 MP 桥开关等 scorpio 特有治理项）
     */
    public static final String CONFIG_PREFIX = "scorpio.id";

    /**
     * 动态号段 key 前缀（37 号修订版——租户隔离在 key 层：
     * scorpio:seq:{tenantId}:{bizKey}，与 cache/trans 的 key 命名族一致）
     */
    public static final String SEQUENCE_KEY_PREFIX = "scorpio:seq:";

    /**
     * 单 namespace（单体现态——微服务化时按 CosId 文案切换 machines.global，
     * 配置变更非代码变更[37 号修订版 namespace 策略节]）
     */
    public static final String NAMESPACE_DEFAULT = "scorpio";

    private IdConstants() {
    }
}
