package com.lvpb.scorpio.framework.job.constant;

/**
 * job 模块常量（30 号规格——key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 */
public final class JobConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.job";

    /**
     * Quartz JobKey 的 group 编码前缀（t{tenantId}:{逻辑分组}——Q3 租户隔离）
     */
    public static final String GROUP_PREFIX = "t";

    /**
     * 分隔符
     */
    public static final String GROUP_SEPARATOR = ":";

    /**
     * SKIP_IF_RUNNING 并发锁 key 前缀（protection LockManager——Q6）
     */
    public static final String CONCURRENT_LOCK_PREFIX = "scorpio:job:lock:";

    /**
     * 留存缺省 90 天（Q10——三层裁决序的文件缺省档）
     */
    public static final int DEFAULT_LOG_RETENTION_DAYS = 90;


    private JobConstants() {
    }
}
