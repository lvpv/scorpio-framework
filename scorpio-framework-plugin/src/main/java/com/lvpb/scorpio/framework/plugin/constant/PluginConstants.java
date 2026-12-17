package com.lvpb.scorpio.framework.plugin.constant;

/**
 * plugin 模块常量（协议契约与 key 空间的单一事实源）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class PluginConstants {

    /**
     * scorpio 自有配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.plugin";

    /**
     * 描述文件路径（插件 jar 内——META-INF/scorpio-plugin.json）
     */
    public static final String DESCRIPTOR_PATH = "META-INF/scorpio-plugin.json";

    /**
     * 描述文件大小上限（层 1——64KiB 防内存攻击）
     */
    public static final int DESCRIPTOR_MAX_BYTES = 64 * 1024;

    /**
     * 企业版功能前缀（ee. 前缀功能受许可门禁）
     */
    public static final String ENTERPRISE_FEATURE_PREFIX = "ee.";

    /**
     * 迁移脚本锚定前缀（描述的 migrations.location 必须在此之下）
     */
    public static final String MIGRATION_PATH_PREFIX = "db/plugin/";

    /**
     * 插件历史表前缀（scorpio_plugin_{id}_history 独立历史表）
     */
    public static final String HISTORY_TABLE_PREFIX = "scorpio_plugin_";

    /**
     * 插件路由前缀（plugin/{pluginId}/**）。
     */
    public static final String ROUTE_PREFIX = "/plugin/";

    /**
     * 运行模式。
     */
    public static final String RUNTIME_IN_PROCESS = "IN_PROCESS";
    /** 固定取值 {@code PROCESS}。 */
    public static final String RUNTIME_PROCESS = "PROCESS";

    private PluginConstants() {
    }
}
