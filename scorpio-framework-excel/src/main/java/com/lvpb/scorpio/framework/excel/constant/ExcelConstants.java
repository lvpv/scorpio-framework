package com.lvpb.scorpio.framework.excel.constant;

/**
 * excel 模块常量（32 号规格——key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 */
public final class ExcelConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.excel";

    /**
     * 任务表状态七态（Q4）
     */
    public static final String TASK_PENDING = "PENDING";
    public static final String TASK_RUNNING = "RUNNING";
    public static final String TASK_SUCCESS = "SUCCESS";
    public static final String TASK_PARTIAL = "PARTIAL";
    public static final String TASK_FAILED = "FAILED";
    public static final String TASK_CANCELED = "CANCELED";
    public static final String TASK_EXPIRED = "EXPIRED";

    /**
     * 任务类型（Q7 表）
     */
    public static final String TASK_TYPE_IMPORT = "IMPORT";
    public static final String TASK_TYPE_EXPORT = "EXPORT";

    private ExcelConstants() {
    }
}
