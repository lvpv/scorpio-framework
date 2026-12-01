package com.lvpb.scorpio.framework.job.schedule;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.job.constant.JobConstants;
import com.lvpb.scorpio.framework.job.registry.JobHandlerRegistry;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import org.jspecify.annotations.Nullable;
import org.quartz.CronScheduleBuilder;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.SimpleScheduleBuilder;
import org.quartz.Trigger;
import org.quartz.ObjectAlreadyExistsException;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * Quartz 调度管理薄壳（30 号 Q1——六方法，yudao SchedulerManager 骨架 + 租户 Key + 手动触发传递）。
 *
 * <p><b>事务直调一致性</b>（Q1 砍状态机的替代）：管理端 Service 在自己的事务内
 * 先写 Store 再调本类——同库事务，双态同生共死。</p>
 *
 * @author lvpb
 */
public class SchedulerManager {

    private final Scheduler scheduler;
    private final JobHandlerRegistry handlerRegistry;

    /**
     * Invoker 类名（JobDetail 构建——全部任务同一 Invoker[Q2 单模式]）。
     */
    private static final Class<com.lvpb.scorpio.framework.job.execute.JobHandlerInvoker> INVOKER_CLASS =
            com.lvpb.scorpio.framework.job.execute.JobHandlerInvoker.class;

    /**
     * 构造注入。
     *
     * @param scheduler       Quartz Scheduler（SB starter 装配）
     * @param handlerRegistry 处理器注册目录（写入校验 RCE 防线）
     */
    public SchedulerManager(Scheduler scheduler, JobHandlerRegistry handlerRegistry) {
        this.scheduler = scheduler;
        this.handlerRegistry = handlerRegistry;
    }

    /**
     * 登记任务（JobDetail + Trigger 一次建——管理端新增/对账 rebuild 用）。
     *
     * @param config 任务配置（已过写入校验）
     * @throws SchedulerException Quartz 异常
     */
    public void schedule(JobConfig config) throws SchedulerException {
        handlerRegistry.assertRegistered(config.handlerCode());
        JobKey jobKey = jobKeyOf(config);
        JobDetail jobDetail = JobBuilder.newJob(INVOKER_CLASS)
                .withIdentity(jobKey)
                .withDescription(StrUtil.nullToEmpty(config.description()))
                .usingJobData(jobDataOf(config))
                .build();
        try {
            scheduler.scheduleJob(jobDetail, triggerOf(config));
        } catch (ObjectAlreadyExistsException alreadyExists) {
            // 41 号遗留⑥（三A-P2）：triggerNow 非原子——getJobDetail null→
            // schedule→再 get 的 check-then-act，两管理员并发触发同一未登记
            // 配置时双 schedule，后者抛 ObjectAlreadyExists 直接炸触发请求。
            // 已存在=登记目标已达成，幂等返回（调用方 reschedule 对齐参数后
            // 继续 trigger）。
            reschedule(config);
        }
    }

    /**
     * 重排（配置变更——CRON/参数/重试策略变更后）。
     *
     * @param config 新配置
     * @throws SchedulerException Quartz 异常
     */
    public void reschedule(JobConfig config) throws SchedulerException {
        TriggerKey triggerKey = triggerKeyOf(config);
        Trigger newTrigger = triggerOf(config);
        scheduler.rescheduleJob(triggerKey, newTrigger);
    }

    /**
     * 移除（配置删除）。
     *
     * @param config 配置
     * @throws SchedulerException Quartz 异常
     */
    public void remove(JobConfig config) throws SchedulerException {
        scheduler.deleteJob(jobKeyOf(config));
    }

    /**
     * 按 JobKey 移除（对账自愈消费——删悬空 Job）。
     *
     * @param jobKey Quartz JobKey
     * @throws SchedulerException Quartz 异常
     */
    public void removeByKey(JobKey jobKey) throws SchedulerException {
        scheduler.deleteJob(jobKey);
    }

    /**
     * 暂停。
     *
     * @param config 配置
     * @throws SchedulerException Quartz 异常
     */
    public void pause(JobConfig config) throws SchedulerException {
        scheduler.pauseJob(jobKeyOf(config));
    }

    /**
     * 恢复。
     *
     * @param config 配置
     * @throws SchedulerException Quartz 异常
     */
    public void resume(JobConfig config) throws SchedulerException {
        scheduler.resumeJob(jobKeyOf(config));
    }

    /**
     * 立即触发（MANUAL——per-trigger dataMap 覆盖传 operator[评审 P2-5]；
     * OPEN_API 触发同入口传 appId）。
     *
     * @param config   配置
     * @param operator 触发人（UserContext 取——管理端）
     * @param appId    开放 API 调用方（open 链——管理端为 null）
     * @throws SchedulerException Quartz 异常
     */
    public void triggerNow(JobConfig config, @Nullable String operator, @Nullable String appId)
            throws SchedulerException {
        JobDetail jobDetail = scheduler.getJobDetail(jobKeyOf(config));
        if (ObjectUtil.isNull(jobDetail)) {
            // 未登记（对账前的新配置）——先登记再触发
            schedule(config);
            jobDetail = scheduler.getJobDetail(jobKeyOf(config));
        }
        scheduler.triggerJob(jobKeyOf(config), triggerData(operator, appId));
    }

    /**
     * 现存 JobKey 集（对账自愈消费——与 Store 启用集做差集[评审 P1-1]）。
     *
     * @return 全部 JobKey
     * @throws SchedulerException Quartz 异常
     */
    public java.util.Set<JobKey> existingJobKeys() throws SchedulerException {
        return scheduler.getJobKeys(org.quartz.impl.matchers.GroupMatcher.anyGroup());
    }

    /**
     * 触发器下次触发时刻（管理端回显——Quartz 实时读替代状态机回显位[Q1]）。
     *
     * @param config 配置
     * @return 下次触发时刻；null 无（已删/已完）
     * @throws SchedulerException Quartz 异常
     */
    public @Nullable LocalDateTime nextFireTime(JobConfig config) throws SchedulerException {
        Trigger trigger = scheduler.getTrigger(triggerKeyOf(config));
        if (ObjectUtil.isNull(trigger)) {
            return null;
        }
        Date next = trigger.getNextFireTime();
        return ObjectUtil.isNull(next) ? null : LocalDateTime.ofInstant(next.toInstant(), ZoneId.systemDefault());
    }

    // ==================== 内部 ====================

    private JobKey jobKeyOf(JobConfig config) {
        return JobKey.jobKey(config.jobName(), JobKeyCodec.encodeGroup(config.tenantId(), config.jobGroup()));
    }

    private TriggerKey triggerKeyOf(JobConfig config) {
        return TriggerKey.triggerKey(config.jobName(), JobKeyCodec.encodeGroup(config.tenantId(), config.jobGroup()));
    }

    /**
     * JobDataMap 配置快照（Q2——触发时锁定配置版本，执行中改配置不影响本次）。
     */
    private org.quartz.JobDataMap jobDataOf(JobConfig config) {
        org.quartz.JobDataMap dataMap = new org.quartz.JobDataMap();
        dataMap.put("jobConfigId", config.id());
        dataMap.put("tenantId", config.tenantId());
        dataMap.put("jobName", config.jobName());
        dataMap.put("handlerCode", config.handlerCode());
        dataMap.put("params", StrUtil.nullToEmpty(config.params()));
        dataMap.put("concurrentPolicy", config.concurrentPolicy());
        dataMap.put("retryCount", config.retryCount());
        dataMap.put("idempotentFlag", config.idempotentFlag());
        dataMap.put("alarmTargets", StrUtil.nullToEmpty(config.alarmTargets()));
        dataMap.put("logRetentionDays", ObjectUtil.isNull(config.logRetentionDays())
                ? -1 : config.logRetentionDays());
        return dataMap;
    }

    /**
     * per-trigger 覆盖（MANUAL operator/OPEN_API appId——评审 P2-5）。
     */
    private org.quartz.JobDataMap triggerData(@Nullable String operator, @Nullable String appId) {
        org.quartz.JobDataMap dataMap = new org.quartz.JobDataMap();
        if (StrUtil.isNotBlank(operator)) {
            dataMap.put("triggerOperator", operator);
            dataMap.put("triggerType", JobLogRecordHolder.TRIGGER_MANUAL);
        }
        if (StrUtil.isNotBlank(appId)) {
            dataMap.put("triggerAppId", appId);
            dataMap.put("triggerType", JobLogRecordHolder.TRIGGER_OPEN_API);
        }
        return dataMap;
    }

    private Trigger triggerOf(JobConfig config) {
        TriggerBuilder<Trigger> builder = TriggerBuilder.newTrigger()
                .withIdentity(triggerKeyOf(config))
                .forJob(jobKeyOf(config));
        if (JobConfig.SCHEDULE_ONCE.equals(config.scheduleType())) {
            if (ObjectUtil.isNull(config.fireOnceTime())) {
                throw new IllegalArgumentException("ONCE 任务缺 fireOnceTime: " + config.jobName());
            }
            Date fireAt = Date.from(config.fireOnceTime()
                    .atZone(JobCronUtils.resolveTimezone(config.timezone())).toInstant());
            return builder.withSchedule(SimpleScheduleBuilder.simpleSchedule()
                            .withMisfireHandlingInstructionFireNow())
                    .startAt(fireAt)
                    .build();
        }
        // CRON（misfire 两策略——Q4；表达式缺省防哨——写入端 CRON 校验已拦，此处兜底防 NPE 告警）
        if (StrUtil.isBlank(config.cronExpression())) {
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

    /**
     * 触发类型常量持有（避免循环依赖 store.JobLogRecord 的静态引用歧义）。
     */
    private static final class JobLogRecordHolder {
        static final String TRIGGER_MANUAL = "MANUAL";
        static final String TRIGGER_OPEN_API = "OPEN_API";
    }
}
