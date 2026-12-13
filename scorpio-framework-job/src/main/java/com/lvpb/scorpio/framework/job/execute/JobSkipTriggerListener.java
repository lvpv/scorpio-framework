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

    @Override
    public String getName() {
        return "scorpio-job-skip";
    }

    @Override
    public void triggerFired(Trigger trigger, JobExecutionContext context) {
        // no-op
    }

    @Override
    public void triggerMisfired(Trigger trigger) {
        // no-op
    }

    @Override
    public void triggerComplete(Trigger trigger, JobExecutionContext context,
                                Trigger.CompletedExecutionInstruction triggerInstructionCode) {
        // no-op
    }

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
