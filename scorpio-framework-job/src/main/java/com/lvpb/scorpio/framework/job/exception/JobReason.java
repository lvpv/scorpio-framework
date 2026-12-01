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
    /** 任务调度需要数据库（Quartz JDBC 集群 JobStore）——请提供 DataSource 或设置 scorpio.job.enabled=false */
    JOB_DATASOURCE_REQUIRED("任务调度需要数据库（Quartz JDBC 集群 JobStore）——请提供 DataSource 或设置 scorpio.job.enabled=false"),
    /** 任务台账设施缺失——JobConfigStore/JobLogStore 均为必需：请由能力中心提供实现（CenterJobConfigStore/CenterJobLogStore）或注册自定义 Store Bean */
    JOB_STORE_REQUIRED("任务台账设施缺失——JobConfigStore/JobLogStore 均为必需：请由能力中心提供实现（CenterJobConfigStore/CenterJobLogStore）或注册自定义 Store Bean");

    private final String message;

    JobReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "job";
    }

    @Override
    public String reason() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
