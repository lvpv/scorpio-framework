package com.lvpb.scorpio.framework.excel.task;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelProperties;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.engine.FesodStreamWriter;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.service.ExcelService;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDataSource;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportHandler;
import com.lvpb.scorpio.framework.excel.spi.ExcelQueryContext;
import com.lvpb.scorpio.framework.excel.spi.ExcelRowSink;
import com.lvpb.scorpio.framework.excel.spi.ExcelSpiRegistry;
import com.lvpb.scorpio.framework.excel.store.ExcelSnapshots;
import com.lvpb.scorpio.framework.excel.store.ExcelTask;
import com.lvpb.scorpio.framework.excel.store.ExcelTaskStore;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;

/**
 * 任务执行器。导入和导出都使用提交时的列快照，不查配置表。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class ExcelTaskExecutor {

    private final ExcelTaskStore taskStore;
    private final ExcelService excelService;
    private final ExcelFileChannel fileChannel;
    private final ScorpioExcelProperties properties;
    private final ExecutorService executorService;
    private final ApplicationEventPublisher eventPublisher;
    private final ExcelSpiRegistry registry;

    /**
     * @param taskStore       任务 Store
     * @param excelService    同步门面
     * @param fileChannel     文件通道
     * @param properties      配置
     * @param executorService 工作线程池
     * @param eventPublisher  事件发布器
     * @param registry        SPI 注册表
     */
    public ExcelTaskExecutor(ExcelTaskStore taskStore, ExcelService excelService, ExcelFileChannel fileChannel,
                             ScorpioExcelProperties properties, ExecutorService executorService,
                             ApplicationEventPublisher eventPublisher, ExcelSpiRegistry registry) {
        this.taskStore = taskStore;
        this.excelService = excelService;
        this.fileChannel = fileChannel;
        this.properties = properties;
        this.executorService = executorService;
        this.eventPublisher = eventPublisher;
        this.registry = registry;
    }

    /**
     * 事件加速认领。认领 CAS 保证重复投递只有一个执行者。
     *
     * @param event 任务事件
     */
    @EventListener
    public void onTaskSubmitted(ExcelTaskEvent event) {
        executorService.submit(() -> executeSafely(event.tenantId(), event.taskId()));
    }

    /**
     * 重新投递（恢复线程用）。
     *
     * @param tenantId 租户
     * @param taskId 任务号
     */
    public void redispatch(@Nullable Long tenantId, String taskId) {
        eventPublisher.publishEvent(new ExcelTaskEvent(tenantId, taskId));
    }

    /**
     * 执行并保证离开 RUNNING。
     *
     * @param tenantId 租户
     * @param taskId 任务号
     */
    public void executeSafely(@Nullable Long tenantId, String taskId) {
        try {
            execute(tenantId, taskId);
        } catch (RuntimeException ex) {
            log.error("[scorpio][excel] 任务执行意外异常: task={}", taskId, ex);
            try {
                taskStore.markFinal(tenantId, taskId, ExcelConstants.TASK_FAILED, failureText(ex));
            } catch (RuntimeException markError) {
                log.error("[scorpio][excel] 任务终态推进失败: task={}", taskId, markError);
            }
        }
    }

    private void execute(@Nullable Long tenantId, String taskId) {
        ExcelTask task = taskStore.findByTaskId(tenantId, taskId).orElse(null);
        if (Objects.isNull(task) || !taskStore.claimRunning(tenantId, taskId)) {
            return;
        }
        TenantContext.setTenantId(tenantId);
        if (Objects.nonNull(task.userId())) {
            UserContext.set(UserInfo.builder().userId(task.userId()).build());
        } else {
            UserContext.clear();
        }
        try {
            TaskOutcome outcome = run(task);
            String finalStatus = outcome.failed() > 0 ? ExcelConstants.TASK_PARTIAL : ExcelConstants.TASK_SUCCESS;
            taskStore.markFinal(tenantId, taskId, finalStatus, outcome.errorMessage());
            log.info("[scorpio][excel] 任务终态 {}: task={} 成功 {} / 失败 {}",
                    finalStatus, taskId, outcome.success(), outcome.failed());
        } catch (ExcelTaskCanceledException ex) {
            taskStore.markFinal(tenantId, taskId, ExcelConstants.TASK_CANCELED, null);
            log.info("[scorpio][excel] 任务已取消: task={}", taskId);
        } catch (RuntimeException ex) {
            log.error("[scorpio][excel] 任务执行失败: task={}", taskId, ex);
            taskStore.markFinal(tenantId, taskId, ExcelConstants.TASK_FAILED, failureText(ex));
        } finally {
            TenantContext.clear();
            UserContext.clear();
        }
    }

    private TaskOutcome run(ExcelTask task) {
        Map<String, Object> params = JsonUtils.toMap(task.paramsJson());
        if (ExcelConstants.TASK_TYPE_IMPORT.equals(task.taskType())) {
            return runImport(task, params);
        }
        return runExport(task, params);
    }

    private TaskOutcome runImport(ExcelTask task, Map<String, Object> params) {
        List<ExcelColumnDefinition> columns = ExcelSnapshots.columns(task.columnsJson());
        if (columns.isEmpty()) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMN_SNAPSHOT_REQUIRED);
        }
        List<ExcelImportRule> rules = ExcelSnapshots.rules(task.rulesJson());
        ExcelImportHandler handler = registry.requireHandler(task.bindingCode());
        ExcelTaskProgressListener listener = taskListener(task);
        ExcelService.ImportResult result;
        if ((!StringUtils.hasText(task.sourceFileId()))) {
            throw new FrameworkException(ExcelReason.EXCEL_IO_FAILED, "导入任务缺少源文件");
        }
        try (InputStream stream = fileChannel.readSource(task.sourceFileId())) {
            if (Objects.isNull(stream)) {
                throw new FrameworkException(ExcelReason.EXCEL_IO_FAILED, "源文件为空");
            }
            result = excelService.importData(stream, columns, rules, handler, params, task.taskId(), listener);
        } catch (IOException ex) {
            throw new FrameworkException(ExcelReason.EXCEL_IO_FAILED, "源文件读取失败", ex);
        }
        if (result.failed() > 0 && !result.errors().isEmpty()) {
            String reportFileId = excelService.publishErrorReport(result.errors(),
                    (Objects.isNull(task.bindingCode()) ? "" : task.bindingCode()));
            taskStore.attachFile(task.tenantId(), task.taskId(), ExcelTaskStore.FileSlot.ERROR_REPORT, reportFileId);
        }
        return new TaskOutcome(result.success(), result.failed(), null);
    }

    private TaskOutcome runExport(ExcelTask task, Map<String, Object> params) {
        List<ExcelColumnDefinition> columns = ExcelSnapshots.columns(task.columnsJson());
        if (columns.isEmpty()) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMN_SNAPSHOT_REQUIRED);
        }
        ExcelDataSource dataSource = registry.requireDataSource(task.bindingCode());
        ExcelTaskProgressListener listener = taskListener(task);
        int batchSize = Math.max(properties.getBatchImportSize(), 1);
        long maxRows = Math.max(properties.getMaxExportRows(), 1);
        Path tempFile = null;
        CountingSink sink = null;
        try {
            tempFile = Files.createTempFile("scorpio-excel-export-", ".xlsx");
            try (OutputStream out = Files.newOutputStream(tempFile)) {
                try (FesodStreamWriter writer = excelService.openWriter(out,
                        (!StringUtils.hasText(task.sheetName()) ? "Sheet1" : task.sheetName()), columns)) {
                    sink = new CountingSink(writer, listener, maxRows, batchSize);
                    dataSource.export(new ExcelQueryContext(
                            task.tenantId(), task.userId(), task.taskId(), params), sink);
                    writer.finish();
                }
            }
            String fileName = artifactName(task);
            try (InputStream uploadStream = Files.newInputStream(tempFile)) {
                String artifactFileId = fileChannel.publishArtifact(uploadStream, fileName, ExcelConstants.XLSX_MEDIA_TYPE);
                taskStore.attachFile(task.tenantId(), task.taskId(), ExcelTaskStore.FileSlot.RESULT, artifactFileId);
            }
            return new TaskOutcome(sink.written(), 0, null);
        } catch (ExcelTaskCanceledException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new FrameworkException(ExcelReason.EXCEL_IO_FAILED, "导出临时文件失败", ex);
        } finally {
            if (Objects.nonNull(sink)) {
                listener.onSegment(sink.written(), sink.written(), 0);
            }
            deleteQuietly(tempFile);
        }
    }

    private ExcelTaskProgressListener taskListener(ExcelTask task) {
        return new ExcelTaskProgressListener() {
            private long lastProcessed;
            private long lastSuccess;
            private long lastFailed;

            @Override
            public void onSegment(long processed, long success, long failed) {
                taskStore.updateProgress(task.tenantId(), task.taskId(), 0,
                        success - lastSuccess, failed - lastFailed, processed - lastProcessed);
                lastProcessed = processed;
                lastSuccess = success;
                lastFailed = failed;
                taskStore.updateHeartbeat(task.tenantId(), task.taskId());
            }

            @Override
            public boolean isCanceled() {
                return taskStore.findByTaskId(task.tenantId(), task.taskId())
                        .map(ExcelTask::cancelFlag)
                        .orElse(false);
            }
        };
    }

    private static String artifactName(ExcelTask task) {
        String name = (!StringUtils.hasText(task.fileName()) ? (!StringUtils.hasText(task.bindingCode()) ? "export" : task.bindingCode()) + "-" + task.taskId() : task.fileName());
        if (!(Objects.nonNull(name) && name.regionMatches(true, name.length() - ".xlsx".length(), ".xlsx", 0, ".xlsx".length()))) {
            name = name + ".xlsx";
        }
        return name;
    }

    private static String failureText(RuntimeException ex) {
        if (ex instanceof FrameworkException framework && (StringUtils.hasText(framework.getMessage()))) {
            return framework.getMessage();
        }
        if ((StringUtils.hasText(ex.getMessage()))) {
            return ex.getMessage();
        }
        return "任务执行异常: " + ex.getClass().getSimpleName();
    }

    private void deleteQuietly(@Nullable Path path) {
        if (Objects.isNull(path)) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.warn("[scorpio][excel] 临时文件清理失败: {}", path);
        }
    }

    /**
     * 按已接收行数卡上限，并在批次边界看取消标记。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    private static final class CountingSink implements ExcelRowSink {

        private final FesodStreamWriter writer;
        private final ExcelTaskProgressListener listener;
        private final long maxRows;
        private final int batchSize;

        private CountingSink(FesodStreamWriter writer, ExcelTaskProgressListener listener,
                             long maxRows, int batchSize) {
            this.writer = writer;
            this.listener = listener;
            this.maxRows = maxRows;
            this.batchSize = batchSize;
        }

        /**
         * 写入。
         *
         * @param row 行
         */
        @Override
        public void write(Map<String, Object> row) {
            long written = writer.written();
            if (written % batchSize == 0 && listener.isCanceled()) {
                throw new ExcelTaskCanceledException();
            }
            if (written >= maxRows) {
                throw new FrameworkException(ExcelReason.EXCEL_EXPORT_ROW_LIMIT_EXCEEDED,
                        "导出行数超过上限 " + maxRows + "——请调大 scorpio.excel.max-export-rows");
            }
            writer.writeRow(row);
            if (writer.written() % batchSize == 0) {
                listener.onSegment(writer.written(), writer.written(), 0);
            }
        }

        /**
         * 返回已经写出的行数。
         *
         * @return 数值
         */
        @Override
        public long written() {
            return writer.written();
        }
    }

    private record TaskOutcome(long success, long failed, @Nullable String errorMessage) {
    }
}
