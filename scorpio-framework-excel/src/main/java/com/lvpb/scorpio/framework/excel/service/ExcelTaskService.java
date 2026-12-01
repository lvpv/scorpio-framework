package com.lvpb.scorpio.framework.excel.service;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelProperties;
import com.lvpb.scorpio.framework.excel.store.ExcelTask;
import com.lvpb.scorpio.framework.excel.store.ExcelTaskStore;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskExecutor;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 任务链门面（32 号 Q4——提交/查询/取消/轮询兜底/过期清理）。
 *
 * <p><b>提交链</b>：写任务行 PENDING（唯一状态源）→ Spring 事件直发（加速器）。
 * <b>查询</b>：租户+用户+任务三重校验（跨租户/跨用户不可见——防探测）。
 * <b>轮询兜底</b>（装配层轻线程周期调 {@link #recoverOnce}）：PENDING 超时补
 * 认领 + RUNNING 僵死置败。<b>过期清理</b>（{@link #cleanExpiredOnce}）：
 * 终态任务到期置 EXPIRED + 三 fileId 走 file 逻辑删（物理删由 file 宽限链接管）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class ExcelTaskService {

    /**
     * PENDING 补认领阈值（创建后 60s 仍未认领——事件丢失判定）
     */
    private static final int PENDING_RECOVER_SECONDS = 60;

    /**
     * RUNNING 僵死阈值（心跳丢失 5 分钟——worker 崩溃判定）
     */
    private static final int STALE_RUNNING_MINUTES = 5;

    private final ExcelTaskStore taskStore;
    private final ExcelTaskExecutor taskExecutor;
    private final ExcelFileChannel fileChannel;
    private final ScorpioExcelProperties properties;

    /**
     * 构造注入。
     *
     * @param taskStore    任务 Store（唯一状态源）
     * @param taskExecutor 任务执行器（事件直发通道）
     * @param fileChannel  产物通道（预签名+过期清理删除）
     * @param properties   配置面（保留期）
     */
    public ExcelTaskService(ExcelTaskStore taskStore, ExcelTaskExecutor taskExecutor,
                            ExcelFileChannel fileChannel, ScorpioExcelProperties properties) {
        this.taskStore = taskStore;
        this.taskExecutor = taskExecutor;
        this.fileChannel = fileChannel;
        this.properties = properties;
    }

    /**
     * 提交导入任务（源文件已上传 file 中心——P2-5 异步导入才落存溯源）。
     *
     * @param tenantId     租户
     * @param userId       触发用户
     * @param configKey    配置键（异步导入走配置链——必填）
     * @param sourceFileId 源文件号
     * @param params       业务参数（任务行快照——上下文恢复）
     * @return 任务号
     */
    public String submitImport(Long tenantId, Long userId, String configKey,
                               String sourceFileId, Map<String, Object> params) {
        return submit(tenantId, userId, ExcelConstants.TASK_TYPE_IMPORT, configKey,
                sourceFileId, params);
    }

    /**
     * 提交导出任务（注册式数据源链）。
     *
     * @param tenantId  租户
     * @param userId    触发用户
     * @param configKey 配置键（sourceCode 数据源引用）
     * @param params    查询参数（数据源消费）
     * @return 任务号
     */
    public String submitExport(Long tenantId, Long userId, String configKey,
                               Map<String, Object> params) {
        return submit(tenantId, userId, ExcelConstants.TASK_TYPE_EXPORT, configKey, null, params);
    }

    /**
     * 查任务（三重校验：租户+用户+任务——防探测）。
     *
     * @param tenantId 租户
     * @param userId   用户（任务归属校验）
     * @param taskId   任务号
     * @return 任务
     */
    public ExcelTask getTask(Long tenantId, Long userId, String taskId) {
        ExcelTask task = requireOwnedTask(tenantId, userId, taskId);
        return task;
    }

    /**
     * 请求取消（标记位——执行线程批次边界检查后自行推进 CANCELED）。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param taskId   任务号
     */
    public void cancel(Long tenantId, Long userId, String taskId) {
        ExcelTask task = requireOwnedTask(tenantId, userId, taskId);
        if (ExcelConstants.TASK_PENDING.equals(task.status())
                || ExcelConstants.TASK_RUNNING.equals(task.status())) {
            taskStore.requestCancel(tenantId, taskId);
        }
    }

    /**
     * 导出产物预签名下载链接（下载入口——同步导出无产物已分流不进本方法）。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param taskId   任务号
     * @return 预签名 URL（10 分钟有效——下载窗口短小可控）
     */
    public String presignResult(Long tenantId, Long userId, String taskId) {
        ExcelTask task = requireOwnedTask(tenantId, userId, taskId);
        if (ObjectUtil.isNull(task.resultFileId())) {
            throw new FrameworkException(ExcelReason.EXCEL_TASK_NOT_FOUND);
        }
        return fileChannel.presignArtifact(task.resultFileId(), java.time.Duration.ofMinutes(10));
    }

    /**
     * 错误报告预签名下载链接（导入失败行的下载入口）。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param taskId   任务号
     * @return 预签名 URL（10 分钟有效）
     */
    public String presignErrorReport(Long tenantId, Long userId, String taskId) {
        ExcelTask task = requireOwnedTask(tenantId, userId, taskId);
        if (ObjectUtil.isNull(task.errorReportFileId())) {
            throw new FrameworkException(ExcelReason.EXCEL_TASK_NOT_FOUND);
        }
        return fileChannel.presignArtifact(task.errorReportFileId(), java.time.Duration.ofMinutes(10));
    }

    /**
     * 轮询兜底一轮（装配层轻线程周期调——PENDING 补认领+RUNNING 僵死置败）。
     */
    public void recoverOnce() {
        LocalDateTime now = LocalDateTime.now();
        // 事件丢失的 PENDING——补发事件（claimRunning CAS 保证幂等）
        for (ExcelTask task : taskStore.listPendingCreatedBefore(
                now.minusSeconds(PENDING_RECOVER_SECONDS), 50)) {
            taskExecutor.redispatch(task.tenantId(), task.taskId());
        }
        // worker 崩溃的 RUNNING——置败（用户修剪重传续传——Q5-Ext 第三层）
        for (ExcelTask task : taskStore.listStaleRunning(
                now.minusMinutes(STALE_RUNNING_MINUTES), 50)) {
            taskStore.markFinal(task.tenantId(), task.taskId(), ExcelConstants.TASK_FAILED,
                    "执行超时（worker 心跳丢失）");
            log.warn("[scorpio][excel] 僵死任务置败: task={} 心跳迟于 {} 分钟",
                    task.taskId(), STALE_RUNNING_MINUTES);
        }
    }

    /**
     * 过期清理一轮（终态任务到期——置 EXPIRED+三文件逻辑删，物理删由 file 宽限链接管）。
     */
    public void cleanExpiredOnce() {
        for (ExcelTask task : taskStore.listExpired(LocalDateTime.now(), 100)) {
            taskStore.markExpired(task.tenantId(), task.taskId());
            deleteQuietly(task.resultFileId());
            deleteQuietly(task.errorReportFileId());
            deleteQuietly(task.sourceFileId());
        }
    }

    // ==================== 内部 ====================

    private String submit(Long tenantId, Long userId, String taskType, String configKey,
                          @Nullable String sourceFileId, Map<String, Object> params) {
        String taskId = IdUtil.simpleUUID();
        ExcelTask task = new ExcelTask(null, tenantId, taskId, taskType, configKey,
                ExcelConstants.TASK_PENDING, userId, JsonUtils.toJson(params),
                sourceFileId, null, null, 0, 0, 0, 0, null, false, null, null, null,
                LocalDateTime.now().plus(properties.getTaskRetention()), null, null);
        taskStore.insert(task);
        // Spring 事件直发（Q4 修正——零 mq；轮询兜底保证最终认领）
        taskExecutor.redispatch(tenantId, taskId);
        log.info("[scorpio][excel] 任务提交: task={} type={} config={} tenant={}",
                taskId, taskType, configKey, tenantId);
        return taskId;
    }

    private ExcelTask requireOwnedTask(Long tenantId, Long userId, String taskId) {
        ExcelTask task = taskStore.findByTaskId(tenantId, taskId)
                .orElseThrow(() -> new FrameworkException(ExcelReason.EXCEL_TASK_NOT_FOUND));
        if (ObjectUtil.isNotNull(task.userId()) && !task.userId().equals(userId)) {
            throw new FrameworkException(ExcelReason.EXCEL_TASK_NOT_FOUND);
        }
        return task;
    }

    private void deleteQuietly(@Nullable String fileId) {
        if (StrUtil.isBlank(fileId)) {
            return;
        }
        try {
            fileChannel.deleteArtifact(fileId);
        } catch (Exception e) {
            log.warn("[scorpio][excel] 过期文件删除失败（下轮清理自愈）: fileId={}", fileId);
        }
    }
}
