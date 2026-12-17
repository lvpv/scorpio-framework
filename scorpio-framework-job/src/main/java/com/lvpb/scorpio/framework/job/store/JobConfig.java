package com.lvpb.scorpio.framework.job.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 任务配置（Store SPI 的配置行契约；管理端 CRUD 的数据面）。
 *
 * @param id               主键
 * @param tenantId         租户（平台任务=1）
 * @param jobName          逻辑任务名
 * @param jobGroup         逻辑分组（Quartz group 编码原料）
 * @param description      描述
 * @param handlerCode      处理器编码，必须已在注册表中
 * @param scheduleType     调度类型（CRON / ONCE）
 * @param cronExpression   CRON 表达式（scheduleType=CRON 时必填）
 * @param fireOnceTime     一次性触发时刻（scheduleType=ONCE 时必填）
 * @param timezone         IANA 时区（显式存储）
 * @param params           任务参数（截断 2000）
 * @param status           状态（0 停用 1 启用）
 * @param concurrentPolicy 并发策略（ALLOW / SKIP_IF_RUNNING）
 * @param misfirePolicy    错过策略（FIRE_ONCE_NOW / DO_NOTHING）
 * @param idempotentFlag   幂等声明（业务承诺书——开启重试的前提[]）
 * @param retryCount       重试次数（0-5；idempotentFlag=true 才可配）
 * @param retryIntervalMs  重试间隔毫秒（空或 0=走全局退避表）
 * @param monitorTimeoutMs 悬挂判定超时毫秒（空或 0=走全局 recoveryTimeout）
 * @param alarmTargets     告警目标地址簿（JSON 列表 [{channel,target}]）
 * @param logRetentionDays 任务级留存天数（三层第一档；null=回落）
 * @param createTime       创建时间（审计）
 * @param updateTime       更新时间
 * @author lvpb
 * @since 2026-12-02
 */
public record JobConfig(
        Long id,
        Long tenantId,
        String jobName,
        String jobGroup,
        @Nullable String description,
        String handlerCode,
        String scheduleType,
        @Nullable String cronExpression,
        @Nullable LocalDateTime fireOnceTime,
        @Nullable String timezone,
        @Nullable String params,
        int status,
        String concurrentPolicy,
        String misfirePolicy,
        boolean idempotentFlag,
        int retryCount,
        @Nullable Integer retryIntervalMs,
        @Nullable Integer monitorTimeoutMs,
        @Nullable String alarmTargets,
        @Nullable Integer logRetentionDays,
        LocalDateTime createTime,
        LocalDateTime updateTime) {

    /**
     * 调度类型常量。
     */
    public static final String SCHEDULE_CRON = "CRON";
    public static final String SCHEDULE_ONCE = "ONCE";

    /**
     * 并发策略常量。
     */
    public static final String CONCURRENT_ALLOW = "ALLOW";
    public static final String CONCURRENT_SKIP_IF_RUNNING = "SKIP_IF_RUNNING";

    /**
     * 错过策略常量。
     */
    public static final String MISFIRE_FIRE_ONCE_NOW = "FIRE_ONCE_NOW";
    public static final String MISFIRE_DO_NOTHING = "DO_NOTHING";
}
