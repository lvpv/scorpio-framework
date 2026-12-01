package com.lvpb.scorpio.framework.datasource.constant;

/**
 * 数据源常量 —— 连接池默认值
 *
 * <p>与 application.yml 中 {@code spring.datasource.dynamic.druid.*} 全局配置保持一致。
 * 命名前缀（tenant_/ext_ 等）由对应模块自行定义：
 * tenant_ 在 framework-tenant，ext_ 在 connector-service，此处不定义。
 *
 * @author lvpb
 * @date 2026-09-08
 */
public final class DataSourceConstants {

    private DataSourceConstants() {
    }

    /** 默认初始连接数 */
    public static final int DEFAULT_INITIAL_SIZE = 1;

    /** 默认最小空闲连接 */
    public static final int DEFAULT_MIN_IDLE = 1;

    /** 默认最大活跃连接 */
    public static final int DEFAULT_MAX_ACTIVE = 20;

    /** 默认获取连接超时（毫秒） */
    public static final long DEFAULT_MAX_WAIT = 60_000L;

    /** 获取连接超时上限（毫秒）—— 超过 30s 大概率连接池耗尽或 DB 不可达，快速失败更安全 */
    public static final long MAX_MAX_WAIT = 30_000L;
}
