package com.lvpb.scorpio.framework.excel.service;

import java.util.Objects;
import java.util.UUID;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelProperties;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDataSource;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.spi.ExcelSpiRegistry;
import com.lvpb.scorpio.framework.excel.store.ExcelSnapshots;
import com.lvpb.scorpio.framework.excel.store.ExcelTask;
import com.lvpb.scorpio.framework.excel.store.ExcelTaskStore;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskExecutor;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 任务提交、查询、取消、恢复与过期清理。提交携带列快照和 handler / 数据源 code。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class ExcelTaskService {

    private static final int PENDING_RECOVER_SECONDS = 60;
    private static final int STALE_RUNNING_MINUTES = 5;

    private final ExcelTaskStore taskStore;
    private final ExcelTaskExecutor taskExecutor;
    private final ExcelFileChannel fileChannel;
    private final ScorpioExcelProperties properties;
    private final ExcelSpiRegistry registry;

    /**
     * @param taskStore    任务 Store
     * @param taskExecutor 执行器
     * @param fileChannel  文件通道
     * @param properties   配置
     * @param registry     SPI 注册表
     */
    public ExcelTaskService(ExcelTaskStore taskStore, ExcelTaskExecutor taskExecutor,
                            ExcelFileChannel fileChannel, ScorpioExcelProperties properties,
                            ExcelSpiRegistry registry) {
        this.taskStore = taskStore;
        this.taskExecutor = taskExecutor;
        this.fileChannel = fileChannel;
        this.properties = properties;
        this.registry = registry;
    }

    /**
     * 提交导入。执行时只用这里的列快照。
     *
     * @param tenantId     租户；无租户传 null
     * @param userId       用户
     * @param handlerCode  {@code ExcelImportHandler.code()}
     * @param sourceFileId 源文件号
     * @param columns      列快照
     * @param rules        导入规则
     * @param params       参数
     * @return 任务号
     */
    public String submitImport(@Nullable Long tenantId, @Nullable Long userId, String handlerCode,
                               String sourceFileId, List<ExcelColumnDefinition> columns,
                               @Nullable List<ExcelImportRule> rules, @Nullable Map<String, Object> params) {
        if (!StringUtils.hasText(handlerCode)) {
            throw new FrameworkException(ExcelReason.EXCEL_IMPORT_HANDLER_NOT_FOUND, "导入任务缺少 handler code");
        }
        registry.requireHandler(handlerCode);
        if ((Objects.isNull(columns) || columns.isEmpty())) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMN_SNAPSHOT_REQUIRED);
        }
        if ((!StringUtils.hasText(sourceFileId))) {
            throw new FrameworkException(ExcelReason.EXCEL_IO_FAILED, "导入任务缺少源文件");
        }
        return submit(tenantId, userId, ExcelConstants.TASK_TYPE_IMPORT, handlerCode,
                ExcelSnapshots.columnsJson(columns), ExcelSnapshots.rulesJson(rules),
                null, null, sourceFileId, params);
    }

    /**
     * 提交导出。列快照优先；为空时在提交当下冻结数据源 {@code definition()}。
     *
     * @param tenantId       租户；无租户传 null
     * @param userId         用户
     * @param dataSourceCode {@code ExcelDataSource.code()}
     * @param columns        列快照；空则取数据源定义
     * @param params         参数
     * @param sheetName      sheet 名
     * @param fileName       产物文件名
     * @return 任务号
     */
    public String submitExport(@Nullable Long tenantId, @Nullable Long userId, String dataSourceCode,
                               @Nullable List<ExcelColumnDefinition> columns, @Nullable Map<String, Object> params,
                               @Nullable String sheetName, @Nullable String fileName) {
        if (!StringUtils.hasText(dataSourceCode)) {
            throw new FrameworkException(ExcelReason.EXCEL_DATA_SOURCE_NOT_FOUND, "导出任务缺少数据源 code");
        }
        ExcelDataSource dataSource = registry.requireDataSource(dataSourceCode);
        List<ExcelColumnDefinition> snapshot = (Objects.isNull(columns) || columns.isEmpty())
                ? dataSource.definition() : columns;
        if ((Objects.isNull(snapshot) || snapshot.isEmpty())) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMN_SNAPSHOT_REQUIRED);
        }
        return submit(tenantId, userId, ExcelConstants.TASK_TYPE_EXPORT, dataSourceCode,
                ExcelSnapshots.columnsJson(snapshot), ExcelSnapshots.rulesJson(List.of()),
                sheetName, fileName, null, params);
    }

    /**
     * 按租户 + 用户 + 任务号查询。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param taskId 任务号
     * @return 任务
     */
    public ExcelTask getTask(@Nullable Long tenantId, @Nullable Long userId, String taskId) {
        return requireOwnedTask(tenantId, userId, taskId);
    }

    /**
     * 请求取消。执行线程在批次边界看到标记后结束。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param taskId 任务号
     */
    public void cancel(@Nullable Long tenantId, @Nullable Long userId, String taskId) {
        ExcelTask task = requireOwnedTask(tenantId, userId, taskId);
        if (ExcelConstants.TASK_PENDING.equals(task.status())
                || ExcelConstants.TASK_RUNNING.equals(task.status())) {
            taskStore.requestCancel(tenantId, taskId);
        }
    }

    /**
     * 导出产物预签名。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param taskId 任务号
     * @return 地址
     */
    public String presignResult(@Nullable Long tenantId, @Nullable Long userId, String taskId) {
        ExcelTask task = requireOwnedTask(tenantId, userId, taskId);
        if (Objects.isNull(task.resultFileId())) {
            throw new FrameworkException(ExcelReason.EXCEL_TASK_NOT_FOUND, "任务没有导出产物");
        }
        return fileChannel.presignArtifact(task.resultFileId(), Duration.ofMinutes(10));
    }

    /**
     * 错误报告预签名。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param taskId 任务号
     * @return 地址
     */
    public String presignErrorReport(@Nullable Long tenantId, @Nullable Long userId, String taskId) {
        ExcelTask task = requireOwnedTask(tenantId, userId, taskId);
        if (Objects.isNull(task.errorReportFileId())) {
            throw new FrameworkException(ExcelReason.EXCEL_TASK_NOT_FOUND, "任务没有错误报告");
        }
        return fileChannel.presignArtifact(task.errorReportFileId(), Duration.ofMinutes(10));
    }

    /**
     * 一轮恢复：超时 PENDING 重派，心跳丢失的 RUNNING 置失败。
     */
    public void recoverOnce() {
        LocalDateTime now = LocalDateTime.now();
        for (ExcelTask task : taskStore.listPendingCreatedBefore(now.minusSeconds(PENDING_RECOVER_SECONDS), 50)) {
            taskExecutor.redispatch(task.tenantId(), task.taskId());
        }
        for (ExcelTask task : taskStore.listStaleRunning(now.minusMinutes(STALE_RUNNING_MINUTES), 50)) {
            taskStore.markFinal(task.tenantId(), task.taskId(), ExcelConstants.TASK_FAILED, "执行超时（worker 心跳丢失）");
            log.warn("[scorpio][excel] 僵死任务置败: task={}", task.taskId());
        }
    }

    /**
     * 一轮过期：终态且到期的任务标 EXPIRED，并删除三个文件槽。
     */
    public void cleanExpiredOnce() {
        for (ExcelTask task : taskStore.listExpired(LocalDateTime.now(), 100)) {
            taskStore.markExpired(task.tenantId(), task.taskId());
            deleteQuietly(task.resultFileId());
            deleteQuietly(task.errorReportFileId());
            deleteQuietly(task.sourceFileId());
        }
    }

    private String submit(@Nullable Long tenantId, @Nullable Long userId, String taskType, String bindingCode,
                          String columnsJson, String rulesJson, @Nullable String sheetName,
                          @Nullable String fileName, @Nullable String sourceFileId,
                          @Nullable Map<String, Object> params) {
        String taskId = UUID.randomUUID().toString().replace("-", "");
        ExcelTask task = ExcelTask.pending(tenantId, taskId, taskType, bindingCode, columnsJson, rulesJson,
                sheetName, fileName, userId, JsonUtils.toJson(Objects.isNull(params) ? Map.of() : params),
                sourceFileId, LocalDateTime.now().plus(properties.getTaskRetention()));
        taskStore.insert(task);
        taskExecutor.redispatch(tenantId, taskId);
        log.info("[scorpio][excel] 任务提交: task={} type={} binding={} tenant={}",
                taskId, taskType, bindingCode, tenantId);
        return taskId;
    }

    private ExcelTask requireOwnedTask(@Nullable Long tenantId, @Nullable Long userId, String taskId) {
        ExcelTask task = taskStore.findByTaskId(tenantId, taskId)
                .orElseThrow(() -> new FrameworkException(ExcelReason.EXCEL_TASK_NOT_FOUND));
        if (Objects.nonNull(task.userId()) && !task.userId().equals(userId)) {
            throw new FrameworkException(ExcelReason.EXCEL_TASK_NOT_FOUND);
        }
        return task;
    }

    private void deleteQuietly(@Nullable String fileId) {
        if ((!StringUtils.hasText(fileId))) {
            return;
        }
        try {
            fileChannel.deleteArtifact(fileId);
        } catch (RuntimeException ex) {
            log.warn("[scorpio][excel] 过期文件删除失败: fileId={}", fileId);
        }
    }
}
