package com.lvpb.scorpio.framework.excel.store;

import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 进程内任务 Store。重启即失，仅作 task 档缺省实现。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public class InMemoryExcelTaskStore implements ExcelTaskStore {

    private final AtomicLong ids = new AtomicLong();
    private final List<State> tasks = new ArrayList<>();

    /**
     * 插入并返回保存后的记录。
     *
     * @param task 任务
     * @return 结果
     */
    @Override
    public synchronized ExcelTask insert(ExcelTask task) {
        State state = State.from(task);
        state.id = ids.incrementAndGet();
        if (Objects.isNull(state.createTime)) {
            state.createTime = LocalDateTime.now();
        }
        state.updateTime = state.createTime;
        tasks.add(state);
        return state.toRecord();
    }

    /**
     * 返回查找按任务标识。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     * @return 结果
     */
    @Override
    public synchronized Optional<ExcelTask> findByTaskId(Long tenantId, String taskId) {
        return find(tenantId, taskId).map(State::toRecord);
    }

    /**
     * 是否把任务认领为运行中。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     * @return 是否满足
     */
    @Override
    public synchronized boolean claimRunning(Long tenantId, String taskId) {
        State state = find(tenantId, taskId).orElse(null);
        if (Objects.isNull(state) || !ExcelConstants.TASK_PENDING.equals(state.status)) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        state.status = ExcelConstants.TASK_RUNNING;
        state.startTime = now;
        state.heartbeatTime = now;
        state.updateTime = now;
        return true;
    }

    /**
     * 更新心跳。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     */
    @Override
    public synchronized void updateHeartbeat(Long tenantId, String taskId) {
        find(tenantId, taskId).ifPresent(state -> {
            LocalDateTime now = LocalDateTime.now();
            state.heartbeatTime = now;
            state.updateTime = now;
        });
    }

    /**
     * 更新进度。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     * @param totalCount 总计次数
     * @param successDelta 成功增量
     * @param failedDelta 失败增量
     * @param processedDelta 已处理增量
     */
    @Override
    public synchronized void updateProgress(Long tenantId, String taskId, long totalCount,
                                            long successDelta, long failedDelta, long processedDelta) {
        find(tenantId, taskId).ifPresent(state -> {
            if (totalCount > 0) {
                state.totalCount = totalCount;
            }
            state.successCount += successDelta;
            state.failedCount += failedDelta;
            state.processedCount += processedDelta;
            state.updateTime = LocalDateTime.now();
        });
    }

    /**
     * attach文件。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     * @param slot slot
     * @param fileId 文件标识
     */
    @Override
    public synchronized void attachFile(Long tenantId, String taskId, FileSlot slot, String fileId) {
        find(tenantId, taskId).ifPresent(state -> {
            switch (slot) {
                case SOURCE -> state.sourceFileId = fileId;
                case RESULT -> state.resultFileId = fileId;
                case ERROR_REPORT -> state.errorReportFileId = fileId;
            }
            state.updateTime = LocalDateTime.now();
        });
    }

    /**
     * mark最终。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     * @param finalStatus 最终状态
     * @param errorMessage 错误说明
     */
    @Override
    public synchronized void markFinal(Long tenantId, String taskId, String finalStatus,
                                       @Nullable String errorMessage) {
        State state = find(tenantId, taskId).orElse(null);
        if (Objects.isNull(state) || !ExcelConstants.TASK_RUNNING.equals(state.status)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        state.status = finalStatus;
        state.errorMessage = errorMessage;
        state.finishTime = now;
        state.updateTime = now;
    }

    /**
     * 请求取消。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     */
    @Override
    public synchronized void requestCancel(Long tenantId, String taskId) {
        find(tenantId, taskId).ifPresent(state -> {
            state.cancelFlag = true;
            state.updateTime = LocalDateTime.now();
        });
    }

    /**
     * 返回列出Stale运行中。
     *
     * @param heartbeatDeadline 心跳截止
     * @param limit 上限
     * @return 结果
     */
    @Override
    public synchronized List<ExcelTask> listStaleRunning(LocalDateTime heartbeatDeadline, int limit) {
        List<ExcelTask> found = new ArrayList<>();
        for (State state : tasks) {
            if (!ExcelConstants.TASK_RUNNING.equals(state.status)) {
                continue;
            }
            LocalDateTime beat = Objects.nonNull(state.heartbeatTime) ? state.heartbeatTime : state.startTime;
            if (Objects.nonNull(beat) && beat.isBefore(heartbeatDeadline)) {
                found.add(state.toRecord());
                if (found.size() >= limit) {
                    break;
                }
            }
        }
        return found;
    }

    /**
     * 返回列出待处理创建之前。
     *
     * @param createdDeadline 创建截止
     * @param limit 上限
     * @return 结果
     */
    @Override
    public synchronized List<ExcelTask> listPendingCreatedBefore(LocalDateTime createdDeadline, int limit) {
        List<ExcelTask> found = new ArrayList<>();
        for (State state : tasks) {
            if (ExcelConstants.TASK_PENDING.equals(state.status)
                    && Objects.nonNull(state.createTime)
                    && state.createTime.isBefore(createdDeadline)) {
                found.add(state.toRecord());
                if (found.size() >= limit) {
                    break;
                }
            }
        }
        return found;
    }

    /**
     * 返回列出Expired。
     *
     * @param now 当前时刻
     * @param limit 上限
     * @return 结果
     */
    @Override
    public synchronized List<ExcelTask> listExpired(LocalDateTime now, int limit) {
        List<ExcelTask> found = new ArrayList<>();
        for (State state : tasks) {
            if (!isTerminal(state.status) || Objects.isNull(state.expireAt) || state.expireAt.isAfter(now)) {
                continue;
            }
            found.add(state.toRecord());
            if (found.size() >= limit) {
                break;
            }
        }
        return found;
    }

    /**
     * markExpired。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     */
    @Override
    public synchronized void markExpired(Long tenantId, String taskId) {
        find(tenantId, taskId).ifPresent(state -> {
            state.status = ExcelConstants.TASK_EXPIRED;
            state.updateTime = LocalDateTime.now();
        });
    }

    /**
     * 删除按任务标识。
     *
     * @param tenantId 租户标识
     * @param taskId 任务标识
     */
    @Override
    public synchronized void deleteByTaskId(Long tenantId, String taskId) {
        tasks.removeIf(state -> sameTask(state, tenantId, taskId));
    }

    private Optional<State> find(Long tenantId, String taskId) {
        for (State state : tasks) {
            if (sameTask(state, tenantId, taskId)) {
                return Optional.of(state);
            }
        }
        return Optional.empty();
    }

    private static boolean sameTask(State state, Long tenantId, String taskId) {
        return Objects.equals(state.tenantId, tenantId) && Objects.equals(state.taskId, taskId);
    }

    private static boolean isTerminal(String status) {
        return ExcelConstants.TASK_SUCCESS.equals(status)
                || ExcelConstants.TASK_PARTIAL.equals(status)
                || ExcelConstants.TASK_FAILED.equals(status)
                || ExcelConstants.TASK_CANCELED.equals(status);
    }

    private static final class State {
        Long id;
        Long tenantId;
        String taskId;
        String taskType;
        String bindingCode;
        String columnsJson;
        String rulesJson;
        String sheetName;
        String fileName;
        String status;
        Long userId;
        String paramsJson;
        String sourceFileId;
        String resultFileId;
        String errorReportFileId;
        long totalCount;
        long successCount;
        long failedCount;
        long processedCount;
        String errorMessage;
        boolean cancelFlag;
        LocalDateTime heartbeatTime;
        LocalDateTime startTime;
        LocalDateTime finishTime;
        LocalDateTime expireAt;
        LocalDateTime createTime;
        LocalDateTime updateTime;

        static State from(ExcelTask task) {
            State state = new State();
            state.id = task.id();
            state.tenantId = task.tenantId();
            state.taskId = task.taskId();
            state.taskType = task.taskType();
            state.bindingCode = task.bindingCode();
            state.columnsJson = task.columnsJson();
            state.rulesJson = task.rulesJson();
            state.sheetName = task.sheetName();
            state.fileName = task.fileName();
            state.status = task.status();
            state.userId = task.userId();
            state.paramsJson = task.paramsJson();
            state.sourceFileId = task.sourceFileId();
            state.resultFileId = task.resultFileId();
            state.errorReportFileId = task.errorReportFileId();
            state.totalCount = task.totalCount();
            state.successCount = task.successCount();
            state.failedCount = task.failedCount();
            state.processedCount = task.processedCount();
            state.errorMessage = task.errorMessage();
            state.cancelFlag = task.cancelFlag();
            state.heartbeatTime = task.heartbeatTime();
            state.startTime = task.startTime();
            state.finishTime = task.finishTime();
            state.expireAt = task.expireAt();
            state.createTime = task.createTime();
            state.updateTime = task.updateTime();
            return state;
        }

        ExcelTask toRecord() {
            return new ExcelTask(id, tenantId, taskId, taskType, bindingCode, columnsJson, rulesJson,
                    sheetName, fileName, status, userId, paramsJson, sourceFileId, resultFileId,
                    errorReportFileId, totalCount, successCount, failedCount, processedCount, errorMessage,
                    cancelFlag, heartbeatTime, startTime, finishTime, expireAt, createTime, updateTime);
        }
    }
}
