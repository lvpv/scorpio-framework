package com.lvpb.scorpio.framework.job.execute;

import java.util.Objects;
import java.util.UUID;

import com.lvpb.scorpio.framework.job.constant.JobIds;
import com.lvpb.scorpio.framework.core.context.ActorType;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.config.ScorpioJobProperties;
import com.lvpb.scorpio.framework.job.constant.JobConstants;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import com.lvpb.scorpio.framework.job.registry.JobHandlerRegistry;
import com.lvpb.scorpio.framework.job.schedule.SchedulerManager;
import com.lvpb.scorpio.framework.job.spi.JobContext;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.JobResult;
import com.lvpb.scorpio.framework.job.spi.NonRetriableException;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import com.lvpb.scorpio.framework.job.store.JobLogRecord;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.quartz.QuartzJobBean;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

/**
 * 任务执行入口。ALLOW 可重叠；SKIP 由 {@link JobSkipTriggerListener} veto。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class JobHandlerInvoker extends QuartzJobBean {

    private final JobHandlerRegistry handlerRegistry;
    private final JobLogStore logStore;
    private final ApplicationContext applicationContext;
    private final com.lvpb.scorpio.framework.job.alarm.JobAlarmDispatcher alarmDispatcher;
    private final ScorpioJobProperties properties;

    /**
     * @param applicationContext Spring
     */
    public JobHandlerInvoker(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
        this.handlerRegistry = applicationContext.getBean(JobHandlerRegistry.class);
        this.logStore = applicationContext.getBean(JobLogStore.class);
        this.alarmDispatcher = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.job.alarm.JobAlarmDispatcher.class).getIfAvailable();
        this.properties = applicationContext.getBean(ScorpioJobProperties.class);
    }

    @Override
    protected void executeInternal(JobExecutionContext executionContext) throws JobExecutionException {
        JobDataMap data = executionContext.getMergedJobDataMap();
        Long jobConfigId = number(data, "jobConfigId");
        Long tenantId = number(data, "tenantId");
        String jobName = data.getString("jobName");
        String jobGroup = data.getString("jobGroup");
        String handlerCode = data.getString("handlerCode");
        String params = data.getString("params");
        int retryCount = data.containsKey("retryCount") ? data.getInt("retryCount") : 0;
        String triggerType = (!StringUtils.hasText(data.getString("triggerType")) ? Boolean.TRUE.equals(data.get(JobConstants.RETRY_FLAG))
                        ? JobLogRecord.TRIGGER_RETRY : JobLogRecord.TRIGGER_SCHEDULED : data.getString("triggerType"));
        String operator = data.getString("triggerOperator");
        String appId = data.getString("triggerAppId");
        this.executionContextAlarmTargets = data.getString("alarmTargets");
        int retried = data.containsKey(JobConstants.RETRY_ATTEMPT_KEY)
                ? data.getInt(JobConstants.RETRY_ATTEMPT_KEY) : 1;
        String traceId = UUID.randomUUID().toString().replace("-", "");
        LocalDateTime scheduledFire = toLocal(executionContext.getScheduledFireTime());

        if (Objects.nonNull(tenantId) && tenantId > 0) {
            TenantContext.setTenantId(tenantId);
        }
        ExecutionIdentityContext.set(ExecutionIdentity.builder()
                .actorType(ActorType.JOB)
                .serviceUserId(null)
                .build());
        TraceContext.setTraceId(traceId);
        long startTime = System.currentTimeMillis();
        Long executionId = null;
        try {
            JobLogRecord record = logStore.append(new JobLogRecord(
                    JobIds.next(), tenantId, jobConfigId, jobName, jobGroup, handlerCode, params,
                    triggerType, operator, appId, scheduledFire, executionContext.getFireInstanceId(),
                    LocalDateTime.now(), null, null, null,
                    JobLogRecord.STATUS_ACCEPTED, null, null, retried - 1, traceId, LocalDateTime.now()));
            executionId = record.id();
            logStore.markRunning(executionId);
            logStore.touchHeartbeat(executionId);

            JobResult result;
            JobHandler handler = handlerRegistry.handlerOf(handlerCode);
            if (Objects.isNull(handler)) {
                throw new FrameworkException(JobReason.JOB_HANDLER_NOT_FOUND);
            }
            com.lvpb.scorpio.framework.job.registry.JobFeatureGate featureGate =
                    applicationContext.getBeanProvider(com.lvpb.scorpio.framework.job.registry.JobFeatureGate.class)
                            .getIfAvailable();
            if (Objects.nonNull(featureGate)) {
                featureGate.beforeExecute(handler, handlerCode);
            }
            JobContext context = new JobContext(jobConfigId, executionId, tenantId, jobName,
                    triggerType, operator, params, traceId, retried);
            result = handler.execute(context);

            long duration = System.currentTimeMillis() - startTime;
            if (result.success()) {
                logStore.markTerminal(executionId, JobLogRecord.STATUS_SUCCESS,
                        (Objects.isNull(result.message()) ? "" : result.message()), null, LocalDateTime.now(), duration);
                restoreOriginalSchedule(executionContext);
                return;
            }
            logStore.markTerminal(executionId, JobLogRecord.STATUS_FAILED,
                    (Objects.isNull(result.message()) ? "" : result.message()), result.message(), LocalDateTime.now(), duration);
            handleFailure(executionContext, retried, retryCount, result.message(), jobName, tenantId, executionId);
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            if (Objects.nonNull(executionId)) {
                logStore.markTerminal(executionId, JobLogRecord.STATUS_FAILED,
                        null, e.getMessage(), LocalDateTime.now(), duration);
            }
            if (isNonRetriable(e)) {
                dispatchAlarm(jobName, tenantId, executionId, e.getMessage());
                restoreOriginalSchedule(executionContext);
                log.error("[scorpio][job] 确定性失败（job: {} | execution: {}）: {}", jobName, executionId, e.getMessage());
            } else {
                handleFailure(executionContext, retried, retryCount, e.getClass().getSimpleName(),
                        jobName, tenantId, executionId);
            }
        } finally {
            TenantContext.clear();
            ExecutionIdentityContext.clear();
            TraceContext.clear();
        }
    }

    private void handleFailure(JobExecutionContext executionContext, int retried, int retryCount,
                               String reason, String jobName, Long tenantId, Long executionId) {
        int cap = Math.min(Math.max(retryCount, 0), properties.getMaxRetryCount());
        if (retried >= cap) {
            dispatchAlarm(jobName, tenantId, executionId, reason);
            restoreOriginalSchedule(executionContext);
            log.warn("[scorpio][job] 重试耗尽（job: {} | retried: {}）: {}", jobName, retried, reason);
            return;
        }
        JobDataMap merged = executionContext.getMergedJobDataMap();
        int intervalMs = merged.containsKey("retryIntervalMs") ? merged.getInt("retryIntervalMs") : 0;
        List<Duration> backoff = properties.getRetryBackoff();
        long waitMillis;
        if (intervalMs > 0) {
            waitMillis = intervalMs;
        } else {
            waitMillis = backoff.isEmpty() ? 1000
                    : backoff.get(Math.min(retried - 1, backoff.size() - 1)).toMillis();
        }
        try {
            org.quartz.Trigger trigger = executionContext.getTrigger();
            JobDataMap retryData = new JobDataMap(executionContext.getMergedJobDataMap());
            retryData.put(JobConstants.RETRY_FLAG, Boolean.TRUE);
            retryData.put(JobConstants.RETRY_ATTEMPT_KEY, retried + 1);
            retryData.put("triggerType", JobLogRecord.TRIGGER_RETRY);
            org.quartz.Trigger delayed = org.quartz.TriggerBuilder.newTrigger()
                    .withIdentity(trigger.getKey())
                    .forJob(trigger.getJobKey())
                    .usingJobData(retryData)
                    .withSchedule(org.quartz.SimpleScheduleBuilder.simpleSchedule()
                            .withMisfireHandlingInstructionFireNow())
                    .startAt(new Date(System.currentTimeMillis() + waitMillis))
                    .build();
            executionContext.getScheduler().rescheduleJob(trigger.getKey(), delayed);
        } catch (org.quartz.SchedulerException e) {
            log.error("[scorpio][job] 退避重排失败（retried: {}）: {}", retried, e.getMessage());
            restoreOriginalSchedule(executionContext);
        }
    }

    private void restoreOriginalSchedule(JobExecutionContext executionContext) {
        JobDataMap merged = executionContext.getMergedJobDataMap();
        if (!Boolean.TRUE.equals(merged.get(JobConstants.RETRY_FLAG))) {
            return;
        }
        try {
            Long jobConfigId = number(merged, "jobConfigId");
            JobConfigStore configStore = applicationContext.getBeanProvider(JobConfigStore.class).getIfAvailable();
            SchedulerManager schedulerManager = applicationContext.getBeanProvider(SchedulerManager.class)
                    .getIfAvailable();
            if (Objects.isNull(configStore) || Objects.isNull(schedulerManager) || Objects.isNull(jobConfigId)) {
                return;
            }
            configStore.findById(jobConfigId).ifPresent(config -> {
                try {
                    schedulerManager.reschedule(config);
                } catch (Exception e) {
                    log.error("[scorpio][job] 恢复原调度失败: {}", e.getMessage());
                }
            });
        } catch (Exception e) {
            log.error("[scorpio][job] 恢复原调度异常: {}", e.getMessage());
        }
    }

    private void dispatchAlarm(String jobName, Long tenantId, @Nullable Long executionId, @Nullable String reason) {
        if (Objects.isNull(alarmDispatcher)) {
            return;
        }
        try {
            alarmDispatcher.dispatch(jobName, tenantId, executionId, reason, executionContextAlarmTargets);
        } catch (Exception e) {
            log.warn("[scorpio][job] 告警分发失败: {}", e.getMessage());
        }
    }

    private static boolean isNonRetriable(Throwable e) {
        Throwable cur = e;
        while (Objects.nonNull(cur)) {
            if (cur instanceof NonRetriableException) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private static @Nullable Long number(JobDataMap data, String key) {
        if (!data.containsKey(key)) {
            return null;
        }
        Object raw = data.get(key);
        return raw instanceof Number n ? n.longValue() : null;
    }

    private static @Nullable LocalDateTime toLocal(Date date) {
        return Objects.isNull(date) ? null : LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault());
    }

    @Nullable
    private String executionContextAlarmTargets;
}
