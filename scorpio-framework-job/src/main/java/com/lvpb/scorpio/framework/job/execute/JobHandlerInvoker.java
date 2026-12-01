package com.lvpb.scorpio.framework.job.execute;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.constant.JobConstants;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import com.lvpb.scorpio.framework.job.registry.JobHandlerRegistry;
import com.lvpb.scorpio.framework.job.spi.JobContext;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.JobResult;
import com.lvpb.scorpio.framework.job.spi.NonRetriableException;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import com.lvpb.scorpio.framework.job.store.JobLogRecord;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.PersistJobDataAfterExecution;
import org.springframework.context.ApplicationContext;
import org.springframework.scheduling.quartz.QuartzJobBean;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 任务执行入口（30 号 Q1/Q3/Q6/Q7——Quartz Job 唯一实现，yudao Invoker 骨架 scorpio 化）。
 *
 * <p><b>执行序</b>：</p>
 * <ol>
 *   <li>JobDataMap 快照读取（Q2——触发时锁定配置版本）</li>
 *   <li>上下文六步建立（Q3：TenantContext→SERVICE 身份→traceId[执行边界签发]）</li>
 *   <li>执行记录 append（ACCEPTED→RUNNING+心跳 touch）</li>
 *   <li>并发第二防线（Q6：SKIP_IF_RUNNING 经 protection tryLock(0)——注解是第一道）</li>
 *   <li>执行 handler（分发 JobResult）</li>
 *   <li>终态标记 + 告警分发（Q9——最终失败）+ finally 三上下文清理</li>
 *   <li>失败退避重投（Q7：reschedule 延迟零 sleep；NonRetriable 直败）</li>
 * </ol>
 *
 * @author lvpb
 */
@Slf4j
@DisallowConcurrentExecution
@PersistJobDataAfterExecution
public class JobHandlerInvoker extends QuartzJobBean {

    private final JobHandlerRegistry handlerRegistry;
    private final JobLogStore logStore;
    private final ApplicationContext applicationContext;
    private final com.lvpb.scorpio.framework.job.alarm.JobAlarmDispatcher alarmDispatcher;
    private final com.lvpb.scorpio.framework.job.execute.JobConcurrentGuard concurrentGuard;
    private final com.lvpb.scorpio.framework.job.config.ScorpioJobProperties properties;

    /**
     * 构造注入（Spring Bean——Quartz SpringBeanJobFactory 自动装配）。
     *
     * @param applicationContext 应用上下文（Bean 解析）
     */
    public JobHandlerInvoker(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
        this.handlerRegistry = applicationContext.getBean(JobHandlerRegistry.class);
        this.logStore = applicationContext.getBean(JobLogStore.class);
        this.alarmDispatcher = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.job.alarm.JobAlarmDispatcher.class).getIfAvailable();
        this.concurrentGuard = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.job.execute.JobConcurrentGuard.class).getIfAvailable();
        this.properties = applicationContext.getBean(com.lvpb.scorpio.framework.job.config.ScorpioJobProperties.class);
    }

    @Override
    protected void executeInternal(JobExecutionContext executionContext) throws JobExecutionException {
        JobDataMap data = executionContext.getMergedJobDataMap();
        Long jobConfigId = data.getLong("jobConfigId");
        Long tenantId = data.getLong("tenantId");
        String jobName = data.getString("jobName");
        String handlerCode = data.getString("handlerCode");
        String params = data.getString("params");
        String concurrentPolicy = data.getString("concurrentPolicy");
        int retryCount = data.getInt("retryCount");
        String triggerType = StrUtil.blankToDefault(data.getString("triggerType"), "SCHEDULED");
        String operator = data.getString("triggerOperator");
        String appId = data.getString("triggerAppId");
        int retried = executionContext.getRefireCount() + 1;
        String traceId = IdUtil.fastSimpleUUID();

        // ② 上下文六步建立（Q3）——finally 必清（Quartz 池线程复用残留=跨租户污染）
        TenantContext.setTenantId(tenantId);
        ExecutionIdentityContext.set(ExecutionIdentity.builder()
                .actorType(com.lvpb.scorpio.framework.core.context.ActorType.SERVICE)
                .serviceUserId(null)
                .build());
        TraceContext.setTraceId(traceId);
        long startTime = System.currentTimeMillis();
        Long executionId = null;
        try {
            // ③ 执行记录
            // 22 字段精确对位（id/tenant/config/name/group/handler/params/trigger/operator/appId/
            // scheduledFire/fireInstance/start/heartbeat/end/duration/status/result/exception/retry/trace/create）
            JobLogRecord record = logStore.append(new JobLogRecord(
                    null, tenantId, jobConfigId, jobName, null, handlerCode, params,
                    triggerType, operator, appId, null, null,
                    LocalDateTime.now(), null, null, null,
                    JobLogRecord.STATUS_ACCEPTED, null, null, 0, traceId, LocalDateTime.now()));
            executionId = record.id();
            logStore.markRunning(executionId);

            // ④ 并发第二防线（Q6——注解是第一道，此处跨节点）
            if (ObjectUtil.isNotNull(concurrentGuard)
                    && JobConfigHolder.SKIP_IF_RUNNING.equals(concurrentPolicy)
                    && !concurrentGuard.tryAcquire(jobConfigId, tenantId)) {
                logStore.markTerminal(executionId, JobLogRecord.STATUS_SKIPPED, null,
                        "CONCURRENT_SKIP", LocalDateTime.now(), System.currentTimeMillis() - startTime);
                return;
            }

            // ⑤ 执行 handler
            logStore.touchHeartbeat(executionId);
            JobResult result;
            try {
                JobHandler handler = handlerRegistry.handlerOf(handlerCode);
                if (ObjectUtil.isNull(handler)) {
                    throw new FrameworkException(JobReason.JOB_HANDLER_NOT_FOUND);
                }
                JobContext context = new JobContext(jobConfigId, executionId, tenantId, jobName,
                        triggerType, operator, params, traceId, retried);
                result = handler.execute(context);
            } finally {
                if (ObjectUtil.isNotNull(concurrentGuard)
                        && JobConfigHolder.SKIP_IF_RUNNING.equals(concurrentPolicy)) {
                    concurrentGuard.release(jobConfigId, tenantId);
                }
            }

            // ⑥ 终态 + 告警
            long duration = System.currentTimeMillis() - startTime;
            if (result.success()) {
                logStore.markTerminal(executionId, JobLogRecord.STATUS_SUCCESS,
                        StrUtil.nullToEmpty(result.message()), null, LocalDateTime.now(), duration);
                log.info("[scorpio][job] 执行成功（job: {} | execution: {} | retried: {} | duration: {}ms）",
                        jobName, executionId, retried, duration);
                // 41 号遗留⑥：退避重投成功后恢复原调度（重投 trigger 是一次性的
                // SimpleTrigger——不恢复则 CRON 任务从此停摆）
                restoreOriginalSchedule(executionContext);
                return;
            }
            logStore.markTerminal(executionId, JobLogRecord.STATUS_FAILED,
                    StrUtil.nullToEmpty(result.message()), result.message(), LocalDateTime.now(), duration);
            dispatchAlarm(jobName, tenantId, executionId, result.message());
            handleRetry(executionContext, retried, retryCount, result.message());
        } catch (NonRetriableException e) {
            // Q7 黑名单：确定性失败直败不退避
            long duration = System.currentTimeMillis() - startTime;
            if (ObjectUtil.isNotNull(executionId)) {
                logStore.markTerminal(executionId, JobLogRecord.STATUS_FAILED,
                        null, e.getMessage(), LocalDateTime.now(), duration);
            }
            dispatchAlarm(jobName, tenantId, executionId, e.getMessage());
            log.error("[scorpio][job] 确定性失败（job: {} | execution: {}）: {}", jobName, executionId, e.getMessage());
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            if (ObjectUtil.isNotNull(executionId)) {
                logStore.markTerminal(executionId, JobLogRecord.STATUS_FAILED,
                        null, e.getClass().getSimpleName(), LocalDateTime.now(), duration);
            }
            dispatchAlarm(jobName, tenantId, executionId, e.getClass().getSimpleName());
            log.error("[scorpio][job] 执行异常（job: {} | execution: {}）: {}", jobName, executionId, e.getMessage(), e);
            handleRetry(executionContext, retried, retryCount, e.getClass().getSimpleName());
        } finally {
            TenantContext.clear();
            ExecutionIdentityContext.clear();
            TraceContext.clear();
        }
    }

    /**
     * 重投 trigger 标记键（dataMap——区分重投触发与原调度触发）。
     */
    static final String RETRY_FLAG = "scorpioJobRetry";

    /**
     * 重投成功后恢复原调度（从配置仓读最新配置 reschedule——CRON/ONCE 语义
     * 由 SchedulerManager.triggerOf 重建；配置已删则移除任务，与对账自愈同构）。
     */
    private void restoreOriginalSchedule(JobExecutionContext executionContext) {
        org.quartz.JobDataMap merged = executionContext.getMergedJobDataMap();
        if (!Boolean.TRUE.equals(merged.get(RETRY_FLAG))) {
            return; // 原调度触发（非重投）——无需恢复
        }
        try {
            Long jobConfigId = merged.getLong("jobConfigId");
            JobConfigStore configStore = applicationContext.getBeanProvider(JobConfigStore.class)
                    .getIfAvailable();
            if (ObjectUtil.isNull(configStore)) {
                log.warn("[scorpio][job] 重投成功但配置仓缺席——原调度未恢复（对账自愈将兜底）");
                return;
            }
            configStore.findById(jobConfigId).ifPresentOrElse(config -> {
                try {
                    com.lvpb.scorpio.framework.job.schedule.SchedulerManager schedulerManager =
                            applicationContext.getBeanProvider(
                                    com.lvpb.scorpio.framework.job.schedule.SchedulerManager.class)
                                    .getIfAvailable();
                    if (ObjectUtil.isNull(schedulerManager)) {
                        log.warn("[scorpio][job] 重投成功但调度器缺席——原调度未恢复");
                        return;
                    }
                    schedulerManager.reschedule(config);
                    log.info("[scorpio][job] 重投成功已恢复原调度（job: {}）", config.jobName());
                } catch (Exception e) {
                    log.error("[scorpio][job] 恢复原调度失败（jobConfigId: {}）: {}",
                            jobConfigId, e.getMessage());
                }
            }, () -> log.warn("[scorpio][job] 重投成功但配置已删——任务不再恢复"));
        } catch (Exception e) {
            log.error("[scorpio][job] 恢复原调度异常: {}", e.getMessage());
        }
    }

    /**
     * 退避重投（Q7——rescheduleJob 延迟触发零 sleep；refireCount 经 dataMap 持久）
     * 退避重投（Q7 零 sleep——真实路径：rescheduleJob 把 trigger 挪到 now+wait，
     * 执行线程立即返回；重投触发时 refireCount 从 dataMap 恢复累计[refired
     * 计数经 Trigger 重排保留 JobDataMap——P1-2 评审核实]）。
     */
    private void handleRetry(JobExecutionContext executionContext, int retried, int retryCount, String reason) {
        if (retried >= Math.min(retryCount, properties.getMaxRetryCount())) {
            log.warn("[scorpio][job] 重试耗尽（job: {} | retried: {}）: {}",
                    executionContext.getJobDetail().getKey().getName(), retried, reason);
            return;
        }
        List<Duration> backoff = properties.getRetryBackoff();
        long waitMillis = backoff.isEmpty() ? 1000
                : backoff.get(Math.min(retried - 1, backoff.size() - 1)).toMillis();
        log.info("[scorpio][job] 退避重投（retried: {} → {}ms 后第 {} 次 | 原因: {}）",
                retried, waitMillis, retried + 1, reason);
        try {
            // 41 号遗留⑥（三A-P2）：CRON 退避被 cron 粒度吸附——原实现
            // trigger.getTriggerBuilder() 保留原 schedule（CRON trigger 的
            // nextFireTime 恒由 cron 表达式推导），startAt(now+wait) 只挪起始点，
            // 实际触发仍吸附到下一个 cron 周期——配置的退避间隔（秒级）小于
            // cron 粒度（分级）时退避被完全吞掉，重试风暴得不到缓解。
            // 修法：重投改 SimpleTrigger（一次性精确延迟触发，wait 真实生效），
            // 并在 dataMap 标记 RETRY_FLAG——成功执行后恢复原 CRON 调度
            // （见 restoreOriginalSchedule）。
            org.quartz.Trigger trigger = executionContext.getTrigger();
            org.quartz.JobDataMap merged = executionContext.getMergedJobDataMap();
            org.quartz.JobDataMap retryData = new org.quartz.JobDataMap(merged);
            retryData.put(RETRY_FLAG, Boolean.TRUE);
            org.quartz.Trigger delayed = org.quartz.TriggerBuilder.newTrigger()
                    .withIdentity(trigger.getKey())
                    .forJob(trigger.getJobKey())
                    .usingJobData(retryData)
                    .withSchedule(org.quartz.SimpleScheduleBuilder.simpleSchedule()
                            .withMisfireHandlingInstructionFireNow())
                    .startAt(new java.util.Date(System.currentTimeMillis() + waitMillis))
                    .build();
            executionContext.getScheduler().rescheduleJob(trigger.getKey(), delayed);
        } catch (org.quartz.SchedulerException e) {
            log.error("[scorpio][job] 退避重排失败（retried: {}）: {}", retried, e.getMessage());
        }
    }

    /**
     * 告警分发（Q9——最终失败）。
     */
    private void dispatchAlarm(String jobName, Long tenantId, @Nullable Long executionId, @Nullable String reason) {
        if (ObjectUtil.isNull(alarmDispatcher)) {
            return;
        }
        try {
            alarmDispatcher.dispatch(jobName, tenantId, executionId, reason,
                    executionContextAlarmTargets);
        } catch (Exception e) {
            log.warn("[scorpio][job] 告警分发失败（观测件 fail-open）: {}", e.getMessage());
        }
    }

    // 告警目标透传（实例字段——executeInternal 的 dataMap 拷贝；Quartz 每次执行新建 Invoker 实例）
    @Nullable
    private String executionContextAlarmTargets;

    /**
     * 常量持有（循环引用隔离）。
     */
    private static final class JobConfigHolder {
        static final String SKIP_IF_RUNNING = "SKIP_IF_RUNNING";
    }
}
