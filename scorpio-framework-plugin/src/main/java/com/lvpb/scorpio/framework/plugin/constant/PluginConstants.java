package com.lvpb.scorpio.framework.plugin.constant;

/**
 * plugin 模块常量（38 号规格——协议契约与 key 空间的单一事实源）。
 *
 * @author lvpb
 */
public final class PluginConstants {

    /**
     * scorpio 自有配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.plugin";

    /**
     * 描述文件路径（插件 jar 内——38 号 Q2：META-INF/scorpio-plugin.json）
     */
    public static final String DESCRIPTOR_PATH = "META-INF/scorpio-plugin.json";

    /**
     * 描述文件大小上限（层 1——64KiB 防内存攻击）
     */
    public static final int DESCRIPTOR_MAX_BYTES = 64 * 1024;

    /**
     * 企业版功能前缀（38 号 Q2/Q3——ee. 前缀功能受许可门禁）
     */
    public static final String ENTERPRISE_FEATURE_PREFIX = "ee.";

    /**
     * 迁移脚本锚定前缀（38 号 Q2/Q6——描述的 migrations.location 必须在此之下）
     */
    public static final String MIGRATION_PATH_PREFIX = "db/plugin/";

    /**
     * 插件历史表前缀（38 号 Q6——scorpio_plugin_{id}_history 独立历史表）
     */
    public static final String HISTORY_TABLE_PREFIX = "scorpio_plugin_";

    /**
     * 插件路由前缀（38 号 Q5——/plugin/{pluginId}/** 转发子上下文）
     */
    public static final String ROUTE_PREFIX = "/plugin/";

    /**
     * ClassLoader parent-first 白名单前缀（38 号 Q5——平台 API 强制走宿主防类身份分裂）
     */
    public static final String[] PARENT_FIRST_PREFIXES = {
            "java.", "javax.", "jakarta.", "jdk.", "sun.", "com.lvpb.scorpio.",
            "org.springframework.", "org.slf4j.", "org.jspecify."
    };

    /**
     * 运行模式（38 号 Q5——描述 runtime 字段值）
     */
    public static final String RUNTIME_IN_PROCESS = "IN_PROCESS";
    public static final String RUNTIME_PROCESS = "PROCESS";

    private PluginConstants() {
    }
}
