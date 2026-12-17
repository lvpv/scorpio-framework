package com.lvpb.scorpio.framework.job.constant;

/**
 * job 模块常量（key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class JobConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.job";

    /**
     * Quartz JobKey 的 group 编码前缀（t{tenantId}:{逻辑分组}——租户隔离）
     */
    public static final String GROUP_PREFIX = "t";

    /**
     * 分隔符
     */
    public static final String GROUP_SEPARATOR = ":";

    /**
     * 重试次数（Trigger JobDataMap——禁止用 getRefireCount）
     */
    public static final String RETRY_ATTEMPT_KEY = "scorpioRetryAttempt";

    /**
     * 重投 Trigger 标记（成功/耗尽后恢复原调度）
     */
    public static final String RETRY_FLAG = "scorpioJobRetry";

    /**
     * 内置清理任务分组（对账不删）
     */
    public static final String SYSTEM_GROUP = "__system__";

    /**
     * 留存缺省 90 天。任务级和动态全局都未配置时使用
     */
    public static final int DEFAULT_LOG_RETENTION_DAYS = 90;


    private JobConstants() {
    }
}
