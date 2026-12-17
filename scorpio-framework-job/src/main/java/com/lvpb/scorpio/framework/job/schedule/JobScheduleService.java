package com.lvpb.scorpio.framework.job.schedule;

import com.lvpb.scorpio.framework.job.constant.JobIds;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.config.ScorpioJobProperties;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import com.lvpb.scorpio.framework.job.registry.JobHandlerRegistry;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import com.lvpb.scorpio.framework.job.store.JobLogRecord;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.quartz.SchedulerException;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 短注册 API（波 2）：台账 + Quartz 同生共死。L1 无 HTTP。
 *
 * @author lvpb
 * @since 2026-12-14
 */
@Slf4j
public class JobScheduleService {

    private final JobConfigStore configStore;
    private final JobLogStore logStore;
    private final SchedulerManager schedulerManager;
    private final JobHandlerRegistry handlerRegistry;
    private final ScorpioJobProperties properties;

    /**
     * @param configStore      配置台账
     * @param logStore         日志台账
     * @param schedulerManager Quartz 薄壳
     * @param handlerRegistry  白名单
     * @param properties       配置面
     */
    public JobScheduleService(JobConfigStore configStore, JobLogStore logStore,
                              SchedulerManager schedulerManager, JobHandlerRegistry handlerRegistry,
                              ScorpioJobProperties properties) {
        this.configStore = configStore;
        this.logStore = logStore;
        this.schedulerManager = schedulerManager;
        this.handlerRegistry = handlerRegistry;
        this.properties = properties;
    }

    /**
     * @return 全部任务
     */
    public List<JobConfig> list() {
        return configStore.listAll();
    }

    /**
     * @param id 主键
     * @return 配置
     */
    public JobConfig require(Long id) {
        return configStore.findById(id)
                .orElseThrow(() -> new FrameworkException(JobReason.JOB_SCHEDULE_FAILED, "任务不存在: " + id));
    }

    /**
     * 登记并按状态挂调度。
     *
     * @param draft 草稿（id 可空）
     * @return 落库后配置
     */
    public JobConfig create(JobConfig draft) {
        validate(draft);
        LocalDateTime now = LocalDateTime.now();
        long id = Objects.isNull(draft.id()) ? JobIds.next() : draft.id();
        JobConfig toInsert = withTimes(withId(draft, id), Objects.isNull(draft.createTime()) ? now : draft.createTime(), now);
        JobConfig stored = configStore.insert(toInsert);
        applyQuartz(stored);
        configStore.markChanged();
        return stored;
    }

    /**
     * 更新配置并重排。
     *
     * @param draft 含 id
     * @return 更新后
     */
    public JobConfig update(JobConfig draft) {
        if (Objects.isNull(draft.id())) {
            throw new FrameworkException(JobReason.JOB_SCHEDULE_FAILED, "更新缺 id");
        }
        validate(draft);
        JobConfig existing = require(draft.id());
        JobConfig stored = withTimes(draft, existing.createTime(), LocalDateTime.now());
        configStore.update(stored);
        applyQuartz(stored);
        configStore.markChanged();
        return stored;
    }

    /**
     * 删台账并卸调度。
     *
     * @param id 主键
     */
    public void delete(Long id) {
        JobConfig existing = require(id);
        try {
            schedulerManager.remove(existing);
        } catch (SchedulerException e) {
            throw wrap(e);
        }
        configStore.deleteById(id);
        configStore.markChanged();
    }

    /**
     * 停用并 pause。
     *
     * @param id 主键
     * @return 更新后
     */
    public JobConfig pause(Long id) {
        JobConfig existing = require(id);
        JobConfig stored = withStatus(existing, 0);
        configStore.update(stored);
        try {
            schedulerManager.pause(stored);
        } catch (SchedulerException e) {
            throw wrap(e);
        }
        return stored;
    }

    /**
     * 启用并 resume（不存在则 schedule）。
     *
     * @param id 主键
     * @return 更新后
     */
    public JobConfig resume(Long id) {
        JobConfig existing = require(id);
        JobConfig stored = withStatus(existing, 1);
        configStore.update(stored);
        applyQuartz(stored);
        try {
            schedulerManager.resume(stored);
        } catch (SchedulerException e) {
            throw wrap(e);
        }
        return stored;
    }

    /**
     * 立即触发。
     *
     * @param id       主键
     * @param operator 操作人
     * @param appId    开放应用
     */
    public void triggerNow(Long id, @Nullable String operator, @Nullable String appId) {
        JobConfig existing = require(id);
        try {
            schedulerManager.triggerNow(existing, operator, appId);
        } catch (SchedulerException e) {
            throw wrap(e);
        }
    }

    /**
     * 暂停某租户全部任务（欠费停用位）。
     *
     * @param tenantId 租户
     */
    public void pauseTenant(Long tenantId) {
        try {
            schedulerManager.pauseTenant(tenantId);
        } catch (SchedulerException e) {
            throw wrap(e);
        }
        for (JobConfig config : configStore.listAll()) {
            if (tenantId.equals(config.tenantId()) && config.status() == 1) {
                configStore.update(withStatus(config, 0));
            }
        }
    }

    /**
     * 热刷动态全局键，并回写 Properties 常用项。
     *
     * @param key   键
     * @param value 值
     */
    public void putGlobal(String key, String value) {
        configStore.putGlobalConfig(key, value);
        if ("log-retention-days".equals(key)) {
            properties.setLogRetentionDays(Integer.parseInt(value.trim()));
        } else if ("max-retry-count".equals(key)) {
            properties.setMaxRetryCount(Integer.parseInt(value.trim()));
        }
    }

    /**
     * @param jobConfigId 任务；null=全部
     * @param limit       条数
     * @return 日志
     */
    public List<JobLogRecord> logs(@Nullable Long jobConfigId, int limit) {
        return logStore.listRecent(jobConfigId, limit);
    }

    /**
     * @param id 执行日志
     * @return 记录
     */
    public java.util.Optional<JobLogRecord> log(Long id) {
        return logStore.findById(id);
    }

    /**
     * 悬挂恢复（RUNNING 超时 → TIMEOUT）。
     *
     * @return 条数
     */
    public int recoverHanging() {
        LocalDateTime now = LocalDateTime.now();
        int recovered = 0;
        for (JobLogRecord row : logStore.listRecent(null, 10_000)) {
            if (!JobLogRecord.STATUS_RUNNING.equals(row.status())
                    && !JobLogRecord.STATUS_ACCEPTED.equals(row.status())) {
                continue;
            }
            java.time.Duration timeout = properties.getRecoveryTimeout();
            if (Objects.nonNull(row.jobConfigId())) {
                JobConfig config = configStore.findById(row.jobConfigId()).orElse(null);
                if (Objects.nonNull(config) && Objects.nonNull(config.monitorTimeoutMs()) && config.monitorTimeoutMs() > 0) {
                    timeout = java.time.Duration.ofMillis(config.monitorTimeoutMs());
                }
            }
            LocalDateTime anchor = Objects.nonNull(row.heartbeatTime()) ? row.heartbeatTime() : row.startTime();
            if (Objects.nonNull(anchor) && anchor.isBefore(now.minus(timeout))) {
                logStore.markTerminal(row.id(), JobLogRecord.STATUS_TIMEOUT, null, "hanging recovered",
                        now, 0);
                recovered++;
            }
        }
        return recovered;
    }

    /**
     * 立即按留存清理（管理端按钮）。
     *
     * @param jobConfigId 任务；空=全局一轮
     * @param days        覆盖天数；空=任务级或全局档
     * @return 删除条数
     */
    public int cleanLogsNow(@Nullable Long jobConfigId, @Nullable Integer days) {
        if (Objects.isNull(jobConfigId)) {
            int before = logStore.listRecent(null, 10_000).size();
            new com.lvpb.scorpio.framework.job.execute.JobLogCleanService(configStore, logStore, properties)
                    .cleanRound();
            return Math.max(before - logStore.listRecent(null, 10_000).size(), 0);
        }
        Integer taskDays = configStore.findById(jobConfigId).map(JobConfig::logRetentionDays).orElse(null);
        int retain = Objects.nonNull(days) && days > 0 ? days
                : (Objects.nonNull(taskDays) && taskDays > 0 ? taskDays : properties.getLogRetentionDays());
        return logStore.cleanExpired(jobConfigId, LocalDateTime.now().minusDays(retain), properties.getCleanupBatch());
    }

    /**
     * @return 处理器 code 列表
     */
    public List<String> handlerCodes() {
        return handlerRegistry.codes();
    }

    private void validate(JobConfig config) {
        handlerRegistry.assertRegistered(config.handlerCode());
        if (config.retryCount() > 0 && !config.idempotentFlag()) {
            throw new FrameworkException(JobReason.JOB_RETRY_REQUIRES_IDEMPOTENT);
        }
        if (JobConfig.SCHEDULE_CRON.equals(config.scheduleType())) {
            JobCronUtils.validateCron(config.cronExpression(),
                    JobCronUtils.resolveTimezone(config.timezone()));
        }
        if (JobConfig.SCHEDULE_ONCE.equals(config.scheduleType()) && Objects.isNull(config.fireOnceTime())) {
            throw new FrameworkException(JobReason.JOB_SCHEDULE_FAILED, "ONCE 任务缺触发时间");
        }
        if ((!StringUtils.hasText(config.jobName())) || (!StringUtils.hasText(config.jobGroup()))) {
            throw new FrameworkException(JobReason.JOB_SCHEDULE_FAILED, "任务名与分组必填");
        }
    }

    private void applyQuartz(JobConfig stored) {
        try {
            if (stored.status() == 1) {
                schedulerManager.schedule(stored);
            } else {
                schedulerManager.schedule(stored);
                schedulerManager.pause(stored);
            }
        } catch (SchedulerException e) {
            throw wrap(e);
        }
    }

    private static JobConfig withId(JobConfig c, long id) {
        return new JobConfig(id, c.tenantId(), c.jobName(), c.jobGroup(), c.description(),
                c.handlerCode(), c.scheduleType(), c.cronExpression(), c.fireOnceTime(), c.timezone(),
                c.params(), c.status(), c.concurrentPolicy(), c.misfirePolicy(), c.idempotentFlag(),
                c.retryCount(), c.retryIntervalMs(), c.monitorTimeoutMs(), c.alarmTargets(),
                c.logRetentionDays(), c.createTime(), c.updateTime());
    }

    private static JobConfig withTimes(JobConfig c, LocalDateTime create, LocalDateTime update) {
        return new JobConfig(c.id(), c.tenantId(), c.jobName(), c.jobGroup(), c.description(),
                c.handlerCode(), c.scheduleType(), c.cronExpression(), c.fireOnceTime(), c.timezone(),
                c.params(), c.status(), c.concurrentPolicy(), c.misfirePolicy(), c.idempotentFlag(),
                c.retryCount(), c.retryIntervalMs(), c.monitorTimeoutMs(), c.alarmTargets(),
                c.logRetentionDays(), create, update);
    }

    private static JobConfig withStatus(JobConfig c, int status) {
        return new JobConfig(c.id(), c.tenantId(), c.jobName(), c.jobGroup(), c.description(),
                c.handlerCode(), c.scheduleType(), c.cronExpression(), c.fireOnceTime(), c.timezone(),
                c.params(), status, c.concurrentPolicy(), c.misfirePolicy(), c.idempotentFlag(),
                c.retryCount(), c.retryIntervalMs(), c.monitorTimeoutMs(), c.alarmTargets(),
                c.logRetentionDays(), c.createTime(), LocalDateTime.now());
    }

    private static FrameworkException wrap(SchedulerException e) {
        return new FrameworkException(JobReason.JOB_SCHEDULE_FAILED, e.getMessage());
    }
}
