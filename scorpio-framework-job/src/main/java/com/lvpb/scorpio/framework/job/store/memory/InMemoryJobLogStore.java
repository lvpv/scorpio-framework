package com.lvpb.scorpio.framework.job.store.memory;

import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobLogRecord;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 任务执行日志的进程内实现。重启即丢。
 *
 * @author lvpb
 * @since 2026-12-03
 */
public class InMemoryJobLogStore implements JobLogStore {

    private final AtomicLong ids = new AtomicLong(1);
    private final ConcurrentHashMap<Long, JobLogRecord> logs = new ConcurrentHashMap<>();

    /**
     * 追加一条执行日志。
     *
     * @param record 记录
     * @return 结果
     */
    @Override
    public JobLogRecord append(JobLogRecord record) {
        long id = Objects.isNull(record.id()) ? ids.getAndIncrement() : record.id();
        JobLogRecord stored = copy(record, id, record.status(), record.heartbeatTime(), record.endTime(),
                record.durationMs(), record.result(), record.exceptionMsg(), record.retryCount());
        logs.put(id, stored);
        return stored;
    }

    /**
     * mark运行中。
     *
     * @param executionId 执行标识
     */
    @Override
    public void markRunning(Long executionId) {
        logs.computeIfPresent(executionId, (k, row) -> copy(row, row.id(), JobLogRecord.STATUS_RUNNING,
                LocalDateTime.now(), row.endTime(), row.durationMs(), row.result(), row.exceptionMsg(), row.retryCount()));
    }

    /**
     * 更新重试次数。
     *
     * @param executionId 执行标识
     * @param retryCount 重试次数
     */
    @Override
    public void updateRetryCount(Long executionId, int retryCount) {
        logs.computeIfPresent(executionId, (k, row) -> copy(row, row.id(), row.status(), row.heartbeatTime(),
                row.endTime(), row.durationMs(), row.result(), row.exceptionMsg(), retryCount));
    }

    /**
     * markTerminal。
     *
     * @param executionId 执行标识
     * @param status 状态
     * @param result 结果
     * @param exceptionMsg exceptionMsg
     * @param endTime 结束时间
     * @param durationMs 耗时毫秒
     */
    @Override
    public void markTerminal(Long executionId, String status, String result, String exceptionMsg,
                             LocalDateTime endTime, long durationMs) {
        logs.computeIfPresent(executionId, (k, row) -> copy(row, row.id(), status, row.heartbeatTime(),
                endTime, durationMs, result, exceptionMsg, row.retryCount()));
    }

    /**
     * touch心跳。
     *
     * @param executionId 执行标识
     */
    @Override
    public void touchHeartbeat(Long executionId) {
        logs.computeIfPresent(executionId, (k, row) -> copy(row, row.id(), row.status(), LocalDateTime.now(),
                row.endTime(), row.durationMs(), row.result(), row.exceptionMsg(), row.retryCount()));
    }

    /**
     * 收回仍挂在执行中的日志。
     *
     * @param before 之前
     * @return 数值
     */
    @Override
    public int recoverHanging(LocalDateTime before) {
        int recovered = 0;
        for (JobLogRecord row : List.copyOf(logs.values())) {
            if (JobLogRecord.STATUS_RUNNING.equals(row.status())
                    && Objects.nonNull(row.heartbeatTime()) && row.heartbeatTime().isBefore(before)) {
                markTerminal(row.id(), JobLogRecord.STATUS_TIMEOUT, null, "hanging recovered",
                        LocalDateTime.now(), 0);
                recovered++;
            }
        }
        return recovered;
    }

    /**
     * 返回列出Recent。
     *
     * @param jobConfigId 任务配置标识
     * @param limit 上限
     * @return 结果
     */
    @Override
    public List<JobLogRecord> listRecent(@Nullable Long jobConfigId, int limit) {
        return logs.values().stream()
                .filter(row -> Objects.isNull(jobConfigId) || jobConfigId.equals(row.jobConfigId()))
                .sorted(Comparator.comparing(JobLogRecord::startTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(Math.max(limit, 0))
                .toList();
    }

    /**
     * 返回清理Expired。
     *
     * @param jobConfigId 任务配置标识
     * @param before 之前
     * @param limit 上限
     * @return 数值
     */
    @Override
    public int cleanExpired(@Nullable Long jobConfigId, LocalDateTime before, int limit) {
        int removed = 0;
        for (JobLogRecord row : List.copyOf(logs.values())) {
            if (removed >= limit) {
                break;
            }
            if (Objects.nonNull(jobConfigId) && !jobConfigId.equals(row.jobConfigId())) {
                continue;
            }
            if (Objects.nonNull(row.startTime()) && row.startTime().isBefore(before)) {
                logs.remove(row.id());
                removed++;
            }
        }
        return removed;
    }

    /**
     * 返回清理GlobalExpired。
     *
     * @param before 之前
     * @param excludeConfigIds 排除配置Ids
     * @param limit 上限
     * @return 数值
     */
    @Override
    public int cleanGlobalExpired(LocalDateTime before, List<Long> excludeConfigIds, int limit) {
        int removed = 0;
        for (JobLogRecord row : List.copyOf(logs.values())) {
            if (removed >= limit) {
                break;
            }
            if (Objects.nonNull(row.jobConfigId()) && excludeConfigIds.contains(row.jobConfigId())) {
                continue;
            }
            if (Objects.nonNull(row.startTime()) && row.startTime().isBefore(before)) {
                logs.remove(row.id());
                removed++;
            }
        }
        return removed;
    }

    /**
     * 返回查找按标识。
     *
     * @param executionId 执行标识
     * @return 结果
     */
    @Override
    public Optional<JobLogRecord> findById(Long executionId) {
        return Optional.ofNullable(logs.get(executionId));
    }

    /**
     * 返回列出留存Configs。
     *
     * @return 结果
     */
    @Override
    public List<JobConfig> listRetentionConfigs() {
        return List.of();
    }

    private static JobLogRecord copy(JobLogRecord row, long id, String status, LocalDateTime heartbeat,
                                     LocalDateTime endTime, Long durationMs, String result, String exceptionMsg,
                                     int retryCount) {
        return new JobLogRecord(
                id, row.tenantId(), row.jobConfigId(), row.jobName(), row.jobGroup(), row.handlerCode(),
                row.params(), row.triggerType(), row.triggerOperator(), row.triggerAppId(),
                row.scheduledFireTime(), row.fireInstanceId(), row.startTime(), heartbeat, endTime, durationMs,
                status, result, exceptionMsg, retryCount, row.traceId(), row.createTime());
    }
}
