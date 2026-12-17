package com.lvpb.scorpio.framework.job.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * job 机制失败原因（非对外 11 位码——处理器/调度/台账防线）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum JobReason implements FrameworkReason {

    /** 任务处理器未注册——配置只能引用 @JobHandler 注册目录内 code */
    JOB_HANDLER_NOT_FOUND("任务处理器未注册——配置只能引用 @JobHandler 注册目录内 code"),
    /** 任务处理器 code 冲突 */
    JOB_HANDLER_DUPLICATE("任务处理器 code 冲突"),
    /** CRON 表达式非法或不支持该时区 */
    JOB_CRON_INVALID("CRON 表达式非法或不支持该时区"),
    /** 时区非法——只接受 IANA 形态（如 Asia/Shanghai） */
    JOB_TIMEZONE_INVALID("时区非法——只接受 IANA 形态（如 Asia/Shanghai）"),
    /** 开启重试需先确认任务幂等（同参数重复执行无重复副作用） */
    JOB_RETRY_REQUIRES_IDEMPOTENT("开启重试需先确认任务幂等（同参数重复执行无重复副作用）"),
    /** 任务调度需要数据库（Quartz JDBC JobStore）——请提供 DataSource 或改用 scorpio.job.profile=memory */
    JOB_DATASOURCE_REQUIRED("任务调度需要数据库（Quartz JDBC JobStore）——请提供 DataSource 或改用 scorpio.job.profile=memory"),
    /** 任务台账设施缺失——JobConfigStore/JobLogStore 均为必需 */
    JOB_STORE_REQUIRED("任务台账设施缺失——JobConfigStore/JobLogStore 均为必需：请注册 Store Bean 或使用默认内存台账"),
    /** scorpio.job.profile 与 spring.quartz.job-store-type 冲突 */
    JOB_PROFILE_CONFLICT("scorpio.job.profile 与 spring.quartz.job-store-type 冲突——memory 对 RAM，jdbc 对 JDBC"),
    /** 调度操作失败 */
    JOB_SCHEDULE_FAILED("任务调度操作失败");

    private final String message;

    JobReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块名。
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "job";
    }

    /**
     * 返回原因码。
     *
     * @return 文本
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 返回默认说明。
     *
     * @return 文本
     */
    @Override
    public String message() {
        return message;
    }
}
