package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobLogRecord;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/**
 * 内存 JobLogStore。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MemoryJobLogStore implements JobLogStore {

    private final AtomicLong ids = new AtomicLong(1);
    private final Map<Long, JobLogRecord> logs = new ConcurrentHashMap<>();
    private final List<JobLogRecord> order = new CopyOnWriteArrayList<>();

    @Override
    public JobLogRecord append(JobLogRecord record) {
        long id = ids.getAndIncrement();
        JobLogRecord saved = new JobLogRecord(id, record.tenantId(), record.jobConfigId(),
                record.jobName(), record.jobGroup(), record.handlerCode(), record.params(),
                record.triggerType(), record.triggerOperator(), record.triggerAppId(),
                record.scheduledFireTime(), record.fireInstanceId(), record.startTime(),
                record.heartbeatTime(), record.endTime(), record.durationMs(), record.status(),
                record.result(), record.exceptionMsg(), record.retryCount(), record.traceId(),
                record.createTime());
        logs.put(id, saved);
        order.add(saved);
        return saved;
    }

    @Override
    public void markRunning(Long executionId) {
        rewrite(executionId, r -> new JobLogRecord(r.id(), r.tenantId(), r.jobConfigId(), r.jobName(),
                r.jobGroup(), r.handlerCode(), r.params(), r.triggerType(), r.triggerOperator(),
                r.triggerAppId(), r.scheduledFireTime(), r.fireInstanceId(), r.startTime(),
                LocalDateTime.now(), r.endTime(), r.durationMs(), JobLogRecord.STATUS_RUNNING,
                r.result(), r.exceptionMsg(), r.retryCount(), r.traceId(), r.createTime()));
    }

    @Override
    public void updateRetryCount(Long executionId, int retryCount) {
        rewrite(executionId, r -> new JobLogRecord(r.id(), r.tenantId(), r.jobConfigId(), r.jobName(),
                r.jobGroup(), r.handlerCode(), r.params(), r.triggerType(), r.triggerOperator(),
                r.triggerAppId(), r.scheduledFireTime(), r.fireInstanceId(), r.startTime(),
                r.heartbeatTime(), r.endTime(), r.durationMs(), r.status(), r.result(),
                r.exceptionMsg(), retryCount, r.traceId(), r.createTime()));
    }

    @Override
    public void markTerminal(Long executionId, String status, String result, String exceptionMsg,
                             LocalDateTime endTime, long durationMs) {
        rewrite(executionId, r -> new JobLogRecord(r.id(), r.tenantId(), r.jobConfigId(), r.jobName(),
                r.jobGroup(), r.handlerCode(), r.params(), r.triggerType(), r.triggerOperator(),
                r.triggerAppId(), r.scheduledFireTime(), r.fireInstanceId(), r.startTime(),
                r.heartbeatTime(), endTime, durationMs, status, result, exceptionMsg,
                r.retryCount(), r.traceId(), r.createTime()));
    }

    @Override
    public void touchHeartbeat(Long executionId) {
        rewrite(executionId, r -> new JobLogRecord(r.id(), r.tenantId(), r.jobConfigId(), r.jobName(),
                r.jobGroup(), r.handlerCode(), r.params(), r.triggerType(), r.triggerOperator(),
                r.triggerAppId(), r.scheduledFireTime(), r.fireInstanceId(), r.startTime(),
                LocalDateTime.now(), r.endTime(), r.durationMs(), r.status(), r.result(),
                r.exceptionMsg(), r.retryCount(), r.traceId(), r.createTime()));
    }

    @Override
    public int recoverHanging(LocalDateTime before) {
        return 0;
    }

    @Override
    public int cleanExpired(Long jobConfigId, LocalDateTime before, int limit) {
        return 0;
    }

    @Override
    public Optional<JobLogRecord> findById(Long executionId) {
        return Optional.ofNullable(logs.get(executionId));
    }

    @Override
    public List<JobConfig> listRetentionConfigs() {
        return List.of();
    }

    public List<JobLogRecord> logs() {
        return new ArrayList<>(order);
    }

    private void rewrite(Long id, Function<JobLogRecord, JobLogRecord> fn) {
        JobLogRecord old = logs.get(id);
        if (old == null) {
            return;
        }
        JobLogRecord neu = fn.apply(old);
        logs.put(id, neu);
        int idx = order.indexOf(old);
        if (idx >= 0) {
            order.set(idx, neu);
        }
    }
}
