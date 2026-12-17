package com.lvpb.scorpio.framework.job.execute;

import com.lvpb.scorpio.framework.job.constant.JobIds;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobLogRecord;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import lombok.extern.slf4j.Slf4j;
import org.quartz.JobExecutionContext;
import org.quartz.JobKey;
import org.quartz.Trigger;
import org.quartz.TriggerListener;
import org.springframework.context.ApplicationContext;

import java.time.LocalDateTime;

/**
 * SKIP_IF_RUNNING：同 JobKey 正在跑则 veto，不排队、不依赖 Redis 锁。
 *
 * @author lvpb
 * @since 2026-12-14
 */
@Slf4j
public class JobSkipTriggerListener implements TriggerListener {

    private final ApplicationContext applicationContext;

    /**
     * @param applicationContext 解析日志台账
     */
    public JobSkipTriggerListener(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    /**
     * 返回读取名称。
     *
     * @return 文本
     */
    @Override
    public String getName() {
        return "scorpio-job-skip";
    }

    /**
     * 触发Fired。
     *
     * @param trigger 触发
     * @param context 上下文
     */
    @Override
    public void triggerFired(Trigger trigger, JobExecutionContext context) {
        // no-op
    }

    /**
     * 触发Misfired。
     *
     * @param trigger 触发
     */
    @Override
    public void triggerMisfired(Trigger trigger) {
        // no-op
    }

    /**
     * 触发完成。
     *
     * @param trigger 触发
     * @param context 上下文
     * @param triggerInstructionCode 触发Instruction编码
     */
    @Override
    public void triggerComplete(Trigger trigger, JobExecutionContext context,
                                Trigger.CompletedExecutionInstruction triggerInstructionCode) {
        // no-op
    }

    /**
     * 是否否决这次任务执行。
     *
     * @param trigger 触发
     * @param context 上下文
     * @return 是否满足
     */
    @Override
    public boolean vetoJobExecution(Trigger trigger, JobExecutionContext context) {
        String policy = context.getMergedJobDataMap().getString("concurrentPolicy");
        if (!JobConfig.CONCURRENT_SKIP_IF_RUNNING.equals(policy)) {
            return false;
        }
        JobKey key = context.getJobDetail().getKey();
        try {
            boolean running = context.getScheduler().getCurrentlyExecutingJobs().stream()
                    .anyMatch(other -> !other.equals(context) && key.equals(other.getJobDetail().getKey()));
            if (running) {
                recordSkip(context);
                return true;
            }
        } catch (Exception e) {
            log.warn("[scorpio][job] SKIP 判定失败，放行本次: {}", e.getMessage());
        }
        return false;
    }

    private void recordSkip(JobExecutionContext context) {
        try {
            JobLogStore logStore = applicationContext.getBean(JobLogStore.class);
            var data = context.getMergedJobDataMap();
            Long jobConfigId = data.get("jobConfigId") instanceof Number n ? n.longValue() : null;
            Long tenantId = data.get("tenantId") instanceof Number n ? n.longValue() : null;
            logStore.append(new JobLogRecord(
                    JobIds.next(), tenantId, jobConfigId, data.getString("jobName"), null,
                    data.getString("handlerCode"), data.getString("params"),
                    JobLogRecord.TRIGGER_SCHEDULED, null, null, null,
                    context.getFireInstanceId(), LocalDateTime.now(), null, LocalDateTime.now(), 0L,
                    JobLogRecord.STATUS_SKIPPED, null, "CONCURRENT_SKIP", 0, null, LocalDateTime.now()));
        } catch (Exception e) {
            log.warn("[scorpio][job] SKIP 日志写入失败: {}", e.getMessage());
        }
    }
}
