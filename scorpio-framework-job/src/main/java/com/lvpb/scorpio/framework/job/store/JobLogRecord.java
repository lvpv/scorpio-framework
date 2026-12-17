package com.lvpb.scorpio.framework.job.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 任务执行日志行（append-only 全字段）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public record JobLogRecord(
        Long id,
        Long tenantId,
        Long jobConfigId,
        String jobName,
        String jobGroup,
        String handlerCode,
        @Nullable String params,
        String triggerType,
        @Nullable String triggerOperator,
        @Nullable String triggerAppId,
        @Nullable LocalDateTime scheduledFireTime,
        @Nullable String fireInstanceId,
        LocalDateTime startTime,
        @Nullable LocalDateTime heartbeatTime,
        @Nullable LocalDateTime endTime,
        @Nullable Long durationMs,
        String status,
        @Nullable String result,
        @Nullable String exceptionMsg,
        int retryCount,
        @Nullable String traceId,
        LocalDateTime createTime) {

    /**
     * 执行状态七态。
     */
    public static final String STATUS_ACCEPTED = "ACCEPTED";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_SKIPPED = "SKIPPED";
    public static final String STATUS_TIMEOUT = "TIMEOUT";
    public static final String STATUS_CANCELED = "CANCELED";

    /**
     * 触发类型五类。
     */
    public static final String TRIGGER_SCHEDULED = "SCHEDULED";
    public static final String TRIGGER_MANUAL = "MANUAL";
    public static final String TRIGGER_OPEN_API = "OPEN_API";
    public static final String TRIGGER_RETRY = "RETRY";
    public static final String TRIGGER_RECOVERY = "RECOVERY";
}
