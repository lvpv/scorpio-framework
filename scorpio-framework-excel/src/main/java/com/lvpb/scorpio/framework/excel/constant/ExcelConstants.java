package com.lvpb.scorpio.framework.excel.constant;

/**
 * excel 模块常量。
 *
 * @author lvpb
 */
public final class ExcelConstants {

    /** 配置前缀 */
    public static final String CONFIG_PREFIX = "scorpio.excel";

    /** 缺省档：同步写出，不装配任务链 */
    public static final String PROFILE_SYNC = "sync";

    /** 任务档：提交、进度、取消、过期，产物走文件通道 */
    public static final String PROFILE_TASK = "task";

    /** 未知列表头：跳过 */
    public static final String UNKNOWN_IGNORE = "ignore";

    /** 未知列表头：失败 */
    public static final String UNKNOWN_ERROR = "error";

    /** xlsx MIME */
    public static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    /** 任务状态 */
    public static final String TASK_PENDING = "PENDING";
    public static final String TASK_RUNNING = "RUNNING";
    public static final String TASK_SUCCESS = "SUCCESS";
    public static final String TASK_PARTIAL = "PARTIAL";
    public static final String TASK_FAILED = "FAILED";
    public static final String TASK_CANCELED = "CANCELED";
    public static final String TASK_EXPIRED = "EXPIRED";

    /** 任务类型 */
    public static final String TASK_TYPE_IMPORT = "IMPORT";
    public static final String TASK_TYPE_EXPORT = "EXPORT";

    private ExcelConstants() {
    }
}
