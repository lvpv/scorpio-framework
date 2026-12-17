package com.lvpb.scorpio.framework.job.schedule;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import com.lvpb.scorpio.framework.job.execute.JobHandlerInvoker;
import com.lvpb.scorpio.framework.job.registry.JobHandlerRegistry;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import org.jspecify.annotations.Nullable;
import org.quartz.CronScheduleBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.ObjectAlreadyExistsException;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Objects;

/**
 * Quartz 调度管理薄壳。消费 Boot 的 Scheduler，不自建 FactoryBean。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class SchedulerManager {

    private static final Class<JobHandlerInvoker> INVOKER_CLASS = JobHandlerInvoker.class;

    private final Scheduler scheduler;
    private final JobHandlerRegistry handlerRegistry;

    /**
     * @param scheduler       Boot Quartz Scheduler
     * @param handlerRegistry 白名单
     */
    public SchedulerManager(Scheduler scheduler, JobHandlerRegistry handlerRegistry) {
        this.scheduler = scheduler;
        this.handlerRegistry = handlerRegistry;
    }

    /**
     * 登记或覆盖 JobDetail + Trigger。
     *
     * @param config 配置
     * @throws SchedulerException Quartz
     */
    public void schedule(JobConfig config) throws SchedulerException {
        validate(config);
        JobKey jobKey = jobKeyOf(config);
        JobDetail jobDetail = JobBuilder.newJob(INVOKER_CLASS)
                .withIdentity(jobKey)
                .storeDurably()
                .withDescription((Objects.isNull(config.description()) ? "" : config.description()))
                .usingJobData(jobDataOf(config))
                .build();
        Trigger trigger = triggerOf(config);
        if (scheduler.checkExists(jobKey)) {
            scheduler.addJob(jobDetail, true);
            if (scheduler.checkExists(trigger.getKey())) {
                scheduler.rescheduleJob(trigger.getKey(), trigger);
            } else {
                scheduler.scheduleJob(trigger);
            }
            return;
        }
        try {
            scheduler.scheduleJob(jobDetail, trigger);
        } catch (ObjectAlreadyExistsException alreadyExists) {
            reschedule(config);
        }
    }

    /**
     * 配置变更：覆盖 JobData 与 Trigger（禁止只改 Trigger 丢并发/重试快照）。
     *
     * @param config 新配置
     * @throws SchedulerException Quartz
     */
    public void reschedule(JobConfig config) throws SchedulerException {
        schedule(config);
    }

    /**
     * 移除。
     *
     * @param config 配置
     * @throws SchedulerException Quartz
     */
    public void remove(JobConfig config) throws SchedulerException {
        scheduler.deleteJob(jobKeyOf(config));
    }

    /**
     * 按 JobKey 移除。
     *
     * @param jobKey key
     * @throws SchedulerException Quartz
     */
    public void removeByKey(JobKey jobKey) throws SchedulerException {
        scheduler.deleteJob(jobKey);
    }

    /**
     * 暂停。
     *
     * @param config 配置
     * @throws SchedulerException Quartz
     */
    public void pause(JobConfig config) throws SchedulerException {
        scheduler.pauseJob(jobKeyOf(config));
    }

    /**
     * 恢复。
     *
     * @param config 配置
     * @throws SchedulerException Quartz
     */
    public void resume(JobConfig config) throws SchedulerException {
        scheduler.resumeJob(jobKeyOf(config));
    }

    /**
     * 暂停租户下全部 scorpio 编码 Job。
     *
     * @param tenantId 租户
     * @throws SchedulerException Quartz
     */
    public void pauseTenant(Long tenantId) throws SchedulerException {
        for (JobKey key : existingJobKeys()) {
            if (tenantId.equals(JobKeyCodec.decodeTenant(key.getGroup()))) {
                scheduler.pauseJob(key);
            }
        }
    }

    /**
     * 立即触发。
     *
     * @param config   配置
     * @param operator 操作人
     * @param appId    开放应用
     * @throws SchedulerException Quartz
     */
    public void triggerNow(JobConfig config, @Nullable String operator, @Nullable String appId)
            throws SchedulerException {
        if (!scheduler.checkExists(jobKeyOf(config))) {
            schedule(config);
        }
        scheduler.triggerJob(jobKeyOf(config), triggerData(operator, appId));
    }

    /**
     * @return 全部 JobKey
     * @throws SchedulerException Quartz
     */
    public java.util.Set<JobKey> existingJobKeys() throws SchedulerException {
        return scheduler.getJobKeys(org.quartz.impl.matchers.GroupMatcher.anyGroup());
    }

    /**
     * @param config 配置
     * @return 下次触发
     * @throws SchedulerException Quartz
     */
    public @Nullable LocalDateTime nextFireTime(JobConfig config) throws SchedulerException {
        Trigger trigger = scheduler.getTrigger(triggerKeyOf(config));
        if (Objects.isNull(trigger)) {
            return null;
        }
        Date next = trigger.getNextFireTime();
        return Objects.isNull(next) ? null : LocalDateTime.ofInstant(next.toInstant(), ZoneId.systemDefault());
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
    }

    JobKey jobKeyOf(JobConfig config) {
        return JobKey.jobKey(config.jobName(), JobKeyCodec.encodeGroup(config.tenantId(), config.jobGroup()));
    }

    private TriggerKey triggerKeyOf(JobConfig config) {
        return TriggerKey.triggerKey(config.jobName(), JobKeyCodec.encodeGroup(config.tenantId(), config.jobGroup()));
    }

    private JobDataMap jobDataOf(JobConfig config) {
        JobDataMap dataMap = new JobDataMap();
        dataMap.put("jobConfigId", config.id());
        dataMap.put("tenantId", config.tenantId());
        dataMap.put("jobName", config.jobName());
        dataMap.put("jobGroup", config.jobGroup());
        dataMap.put("handlerCode", config.handlerCode());
        dataMap.put("params", (Objects.isNull(config.params()) ? "" : config.params()));
        dataMap.put("concurrentPolicy", config.concurrentPolicy());
        dataMap.put("retryCount", config.retryCount());
        dataMap.put("retryIntervalMs", Objects.isNull(config.retryIntervalMs()) ? 0 : config.retryIntervalMs());
        dataMap.put("monitorTimeoutMs", Objects.isNull(config.monitorTimeoutMs()) ? 0 : config.monitorTimeoutMs());
        dataMap.put("idempotentFlag", config.idempotentFlag());
        dataMap.put("alarmTargets", (Objects.isNull(config.alarmTargets()) ? "" : config.alarmTargets()));
        dataMap.put("logRetentionDays", Objects.isNull(config.logRetentionDays())
                ? -1 : config.logRetentionDays());
        return dataMap;
    }

    private JobDataMap triggerData(@Nullable String operator, @Nullable String appId) {
        JobDataMap dataMap = new JobDataMap();
        if ((StringUtils.hasText(operator))) {
            dataMap.put("triggerOperator", operator);
            dataMap.put("triggerType", "MANUAL");
        }
        if ((StringUtils.hasText(appId))) {
            dataMap.put("triggerAppId", appId);
            dataMap.put("triggerType", "OPEN_API");
        }
        return dataMap;
    }

    private Trigger triggerOf(JobConfig config) {
        TriggerBuilder<Trigger> builder = TriggerBuilder.newTrigger()
                .withIdentity(triggerKeyOf(config))
                .forJob(jobKeyOf(config));
        if (JobConfig.SCHEDULE_ONCE.equals(config.scheduleType())) {
            if (Objects.isNull(config.fireOnceTime())) {
                throw new IllegalArgumentException("ONCE 任务缺 fireOnceTime: " + config.jobName());
            }
            Date fireAt = Date.from(config.fireOnceTime()
                    .atZone(JobCronUtils.resolveTimezone(config.timezone())).toInstant());
            return builder.withSchedule(SimpleScheduleBuilder.simpleSchedule()
                            .withMisfireHandlingInstructionFireNow())
                    .startAt(fireAt)
                    .build();
        }
        if ((!StringUtils.hasText(config.cronExpression()))) {
            throw new IllegalArgumentException("CRON 任务缺表达式: " + config.jobName());
        }
        CronScheduleBuilder cronBuilder = CronScheduleBuilder
                .cronSchedule(config.cronExpression())
                .inTimeZone(java.util.TimeZone.getTimeZone(
                        JobCronUtils.resolveTimezone(config.timezone())));
        if (JobConfig.MISFIRE_DO_NOTHING.equals(config.misfirePolicy())) {
            cronBuilder = cronBuilder.withMisfireHandlingInstructionDoNothing();
        } else {
            cronBuilder = cronBuilder.withMisfireHandlingInstructionFireAndProceed();
        }
        return builder.withSchedule(cronBuilder).build();
    }
}
