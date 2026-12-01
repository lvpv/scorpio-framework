package com.lvpb.scorpio.framework.excel.task;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelProperties;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.engine.FesodStreamWriter;
import com.lvpb.scorpio.framework.excel.service.ExcelService;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDataSource;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportHandler;
import com.lvpb.scorpio.framework.excel.spi.ExcelQueryContext;
import com.lvpb.scorpio.framework.excel.spi.ExcelRowSink;
import com.lvpb.scorpio.framework.excel.store.ExcelColumnConfig;
import com.lvpb.scorpio.framework.excel.store.ExcelColumnStore;
import com.lvpb.scorpio.framework.excel.store.ExcelConfig;
import com.lvpb.scorpio.framework.excel.store.ExcelConfigStore;
import com.lvpb.scorpio.framework.excel.store.ExcelTask;
import com.lvpb.scorpio.framework.excel.store.ExcelTaskStore;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * 任务执行器（32 号 Q4——Spring 事件直发认领+专用线程池执行+上下文恢复六步）。
 *
 * <p><b>执行链</b>：@EventListener 收事件（加速器）→ 线程池提交 → claimRunning
 * CAS 认领（PENDING→RUNNING——多 worker 竞争唯一胜出）→ 上下文恢复（任务行
 * 恢复 tenantId/userId/params——mq 调度器同款六步）→ 执行（IMPORT/EXPORT
 * 分链）→ 终态推进（SUCCESS/PARTIAL/FAILED/CANCELED——CAS RUNNING→终态）。
 * <b>取消</b>：段边界查 cancel_flag 抛 {@link ExcelTaskCanceledException}。</p>
 *
 * <p><b>IMPORT 链</b>：配置链（configKey→config→列配置→columns+rules 两模型
 * 映射）→ handler 注册表取 code → file 中心拉源文件（BROWSE——worker 内部
 * 处理非用户下载）→ ExcelService.importData（listener 进度/取消）→ 失败行
 * 生成错误报告上传挂接。<b>EXPORT 链</b>：数据源注册表取 code → 临时文件
 * 形态写（评审 P2-3 双内存规避）→ 上传 file 中心挂 result。</p>
 *
 * @author lvpb
 */
@Slf4j
public class ExcelTaskExecutor {

    private final ExcelTaskStore taskStore;
    private final ExcelConfigStore configStore;
    private final ExcelColumnStore columnStore;
    private final ExcelService excelService;
    private final ExcelFileChannel fileChannel;
    private final ScorpioExcelProperties properties;
    private final ExecutorService executorService;
    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, ExcelDataSource> dataSources = new HashMap<>();
    private final Map<String, ExcelImportHandler> handlers = new HashMap<>();

    /**
     * 构造注入。
     *
     * @param taskStore       任务 Store（唯一状态源）
     * @param configStore     配置 Store
     * @param columnStore     列配置 Store
     * @param excelService    excel 门面（导入编排/错误报告）
     * @param fileService     文件服务（源文件拉取/产物上传）
     * @param properties      配置面
     * @param executorService 专用线程池（装配层建池注入——@Async Bean 名解耦）
     * @param eventPublisher  事件发布器（轮询兜底重派用——同 publish 通道）
     * @param dataSources     数据源 SPI 集（code 注册表）
     * @param handlers        导入处理器 SPI 集（code 注册表）
     */
    public ExcelTaskExecutor(ExcelTaskStore taskStore, ExcelConfigStore configStore,
                             ExcelColumnStore columnStore, ExcelService excelService,
                             ExcelFileChannel fileChannel, ScorpioExcelProperties properties,
                             ExecutorService executorService,
                             ApplicationEventPublisher eventPublisher,
                             List<ExcelDataSource> dataSources, List<ExcelImportHandler> handlers) {
        this.taskStore = taskStore;
        this.configStore = configStore;
        this.columnStore = columnStore;
        this.excelService = excelService;
        this.fileChannel = fileChannel;
        this.properties = properties;
        this.executorService = executorService;
        this.eventPublisher = eventPublisher;
        for (ExcelDataSource dataSource : dataSources) {
            this.dataSources.putIfAbsent(dataSource.code(), dataSource);
        }
        for (ExcelImportHandler handler : handlers) {
            this.handlers.putIfAbsent(handler.code(), handler);
        }
    }

    /**
     * 事件消费（加速通道——认领 CAS 保证幂等，多事件重复投递无害）。
     *
     * @param event 任务事件
     */
    @EventListener
    public void onTaskSubmitted(ExcelTaskEvent event) {
        executorService.submit(() -> executeSafely(event.tenantId(), event.taskId()));
    }

    /**
     * 轮询兜底重派入口（PENDING 超时任务的补认领——TaskService 轮询线程调）。
     *
     * @param tenantId 租户
     * @param taskId   任务号
     */
    public void redispatch(Long tenantId, String taskId) {
        eventPublisher.publishEvent(new ExcelTaskEvent(tenantId, taskId));
    }

    /**
     * 安全执行（异常全兜——终态保证：任何路径任务行都离开 RUNNING）。
     */
    void executeSafely(Long tenantId, String taskId) {
        try {
            execute(tenantId, taskId);
        } catch (Exception e) {
            log.error("[scorpio][excel] 任务执行意外异常: task={}", taskId, e);
            try {
                taskStore.markFinal(tenantId, taskId, ExcelConstants.TASK_FAILED,
                        "任务执行异常: " + e.getClass().getSimpleName());
            } catch (Exception markError) {
                log.error("[scorpio][excel] 任务终态推进失败（僵死回收线程将接管）: task={}", taskId, markError);
            }
        }
    }

    private void execute(Long tenantId, String taskId) {
        ExcelTask task = taskStore.findByTaskId(tenantId, taskId).orElse(null);
        if (ObjectUtil.isNull(task)) {
            return;
        }
        // 认领 CAS——已被认领/已终态直接让位
        if (!taskStore.claimRunning(tenantId, taskId)) {
            return;
        }
        // 上下文恢复（mq EventContextRestorer 同款形态——tenantId+userId 两锚；
        // 任务行不落完整身份五元组[角色/权限集随会话走]，worker 内 handler 调
        // hasPermission 将因权限集缺失而 false[fail-closed]——治理位归展示层，
        // 任务链数据处理不应依赖权限判定，此为跨模块[excel/mq]一致的既有形态）
        TenantContext.setTenantId(tenantId);
        if (ObjectUtil.isNotNull(task.userId())) {
            UserContext.set(UserInfo.builder().userId(task.userId()).build());
        }
        try {
            TaskOutcome outcome = run(task);
            String finalStatus = outcome.canceled() ? ExcelConstants.TASK_CANCELED
                    : outcome.failed() > 0 ? ExcelConstants.TASK_PARTIAL
                    : ExcelConstants.TASK_SUCCESS;
            taskStore.markFinal(tenantId, taskId, finalStatus, outcome.errorMessage());
            log.info("[scorpio][excel] 任务终态 {}: task={} type={} 成功 {} / 失败 {}",
                    finalStatus, taskId, task.taskType(), outcome.success(), outcome.failed());
        } catch (ExcelTaskCanceledException e) {
            taskStore.markFinal(tenantId, taskId, ExcelConstants.TASK_CANCELED, null);
            log.info("[scorpio][excel] 任务已取消: task={}", taskId);
        } catch (Exception e) {
            log.error("[scorpio][excel] 任务执行失败: task={}", taskId, e);
            taskStore.markFinal(tenantId, taskId, ExcelConstants.TASK_FAILED,
                    "任务执行异常: " + e.getClass().getSimpleName());
        } finally {
            TenantContext.clear();
            UserContext.clear();
        }
    }

    /**
     * 执行分链（IMPORT/EXPORT）。
     */
    private TaskOutcome run(ExcelTask task) {
        Map<String, Object> params = JsonUtils.toMap(task.paramsJson());
        Map<String, Object> safeParams = ObjectUtil.defaultIfNull(params, Map.of());
        if (ExcelConstants.TASK_TYPE_IMPORT.equals(task.taskType())) {
            return runImport(task, safeParams);
        }
        return runExport(task, safeParams);
    }

    /**
     * IMPORT 链：配置链→handler→源文件→流式导入→错误报告。
     */
    private TaskOutcome runImport(ExcelTask task, Map<String, Object> params) {
        ImportChain chain = resolveImportChain(task);
        ExcelTaskProgressListener listener = taskListener(task);
        ExcelService.ImportResult result;
        try (InputStream stream = fileChannel.readSource(task.sourceFileId())) {
            result = excelService.importData(stream, chain.columns(), chain.rules(),
                    chain.handler(), params, listener);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("源文件读取失败: " + e.getMessage(), e);
        }
        // 错误报告（失败行>0——上传挂接，修剪重传的凭证）
        if (result.failed() > 0 && !result.errors().isEmpty()) {
            String reportFileId = excelService.uploadErrorReport(result.errors(),
                    StrUtil.nullToEmpty(task.configKey()));
            taskStore.attachFile(task.tenantId(), task.taskId(),
                    ExcelTaskStore.FileSlot.ERROR_REPORT, reportFileId);
        }
        return new TaskOutcome(result.success(), result.failed(), null, false);
    }

    /**
     * EXPORT 链：数据源→临时文件写（P2-3）→上传 file 挂 result。
     */
    private TaskOutcome runExport(ExcelTask task, Map<String, Object> params) {
        if (StrUtil.isBlank(task.configKey())) {
            throw new IllegalStateException("导出任务缺 configKey（注册式导出必填）");
        }
        ExcelConfig config = configStore.findByKey(task.tenantId(), task.configKey())
                .orElseThrow(() -> new IllegalStateException("导出配置不存在: " + task.configKey()));
        ExcelDataSource dataSource = dataSources.get(config.sourceCode());
        if (ObjectUtil.isNull(dataSource)) {
            throw new IllegalStateException("导出数据源未注册: " + config.sourceCode());
        }
        List<ExcelColumnDefinition> columns = dataSource.definition();
        ExcelTaskProgressListener listener = taskListener(task);
        Path tempFile = null;
        try {
            // 临时文件形态（评审 P2-3——Excel 写出流与 file 缓存双内存规避；
            // 上限判定内联 progressSink 逐行执行——评审 P1-3 修复，不写完再报）
            tempFile = Files.createTempFile("scorpio-excel-export-", ".xlsx");
            long written;
            try (FesodStreamWriter writer = new FesodStreamWriter(
                    Files.newOutputStream(tempFile), StrUtil.blankToDefault(config.sheetName(), "Sheet1"),
                    columns, excelService.formatter())) {
                dataSource.export(new ExcelQueryContext(task.tenantId(), task.userId(), params),
                        progressSink(writer, listener));
                writer.finish();
                written = writer.written();
            }
            // 发布产物挂 result（FileInputStream 逐块读——流不驻留；经通道 SPI 不直依赖 file）
            try (InputStream uploadStream = Files.newInputStream(tempFile)) {
                String artifactFileId = fileChannel.publishArtifact(
                        uploadStream,
                        StrUtil.blankToDefault(config.fileName(),
                                task.configKey() + "-" + task.taskId()) + ".xlsx",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
                taskStore.attachFile(task.tenantId(), task.taskId(),
                        ExcelTaskStore.FileSlot.RESULT, artifactFileId);
            }
            return new TaskOutcome(written, 0, null, false);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("导出临时文件失败: " + e.getMessage(), e);
        } finally {
            deleteQuietly(tempFile);
        }
    }

    /**
     * 进度 RowSink（导出链的段边界——500 行一批的天然检查点）。
     *
     * <p><b>逐行上限判定</b>（评审 P1-3 修复）：原实现全部写完后才检查
     * written > maxExportRows——500 万行场景先写完几 GB 临时文件再抛错
     * （马后炮）；现对齐同步链（ExcelService.export 逐行判定）在 write 内
     * 内联检查，超限即刻抛——临时文件只多一行垃圾行即终止。</p>
     */
    private ExcelRowSink progressSink(FesodStreamWriter writer, ExcelTaskProgressListener listener) {
        return new ExcelRowSink() {
            private long segmentWritten;

            @Override
            public void write(Map<String, Object> row) {
                if (listener.isCanceled()) {
                    throw new ExcelTaskCanceledException();
                }
                if (writer.written() >= properties.getMaxExportRows()) {
                    // 逐行判定（写满即拒——与同步链一致，不写完再报）
                    throw new IllegalStateException("导出行数超上限: " + properties.getMaxExportRows());
                }
                writer.writeRow(row);
                segmentWritten++;
                if (segmentWritten >= 500) {
                    listener.onSegment(writer.written(), writer.written(), 0);
                    segmentWritten = 0;
                }
            }

            @Override
            public long written() {
                return writer.written();
            }
        };
    }

    /**
     * 取消查询节流窗口（批边界高频调用——毫秒级窗口内返回缓存，防打爆任务表）。
     */
    private static final long CANCEL_CHECK_INTERVAL_MS = 5_000;

    /**
     * 任务进度监听（段边界→差值上报+心跳；取消→查任务行 cancel_flag，5s 节流）。
     *
     * <p><b>差值换算</b>（评审 P0-1 修复）：ExcelService 的批边界回调传<b>累计值</b>
     * （summary.total 等），而 updateProgress 的 SQL 是<b>增量累加</b>语义
     * （SET count = count + delta）——直传累计值会在多批场景指数膨胀
     * （批1:200 → 批2:200+400=600 → 批3:600+600=1200）。闭包内记上次快照，
     * onSegment 时算差值 delta = current - last 再转发。
     * <b>取消检查频率</b>（评审 P2-3 登记）：导入链每批一次（200 行批边界——
     * 记录 7 同边界）、导出链每行一次（progressSink 内联）但 5s 节流保护
     * ——两链取消响应窗口最坏均 ≤5s。</p>
     */
    private ExcelTaskProgressListener taskListener(ExcelTask task) {
        return new ExcelTaskProgressListener() {
            private long lastCancelCheckAt;
            private boolean cachedCanceled;
            private long lastProcessed;
            private long lastSuccess;
            private long lastFailed;

            @Override
            public void onSegment(long processed, long success, long failed) {
                // 累计值→增量差值（首报即全量——last 初始 0）
                taskStore.updateProgress(task.tenantId(), task.taskId(), 0,
                        success - lastSuccess, failed - lastFailed, processed - lastProcessed);
                lastProcessed = processed;
                lastSuccess = success;
                lastFailed = failed;
                taskStore.updateHeartbeat(task.tenantId(), task.taskId());
            }

            @Override
            public boolean isCanceled() {
                long now = System.currentTimeMillis();
                if (now - lastCancelCheckAt < CANCEL_CHECK_INTERVAL_MS) {
                    return cachedCanceled;
                }
                lastCancelCheckAt = now;
                cachedCanceled = taskStore.findByTaskId(task.tenantId(), task.taskId())
                        .map(ExcelTask::cancelFlag).orElse(false);
                return cachedCanceled;
            }
        };
    }

    /**
     * IMPORT 配置链（configKey→config→列配置两模型映射+handler 注册表）。
     */
    private ImportChain resolveImportChain(ExcelTask task) {
        if (StrUtil.isBlank(task.configKey())) {
            throw new IllegalStateException("导入任务缺 configKey（异步导入走配置链）");
        }
        ExcelConfig config = configStore.findByKey(task.tenantId(), task.configKey())
                .orElseThrow(() -> new IllegalStateException("导入配置不存在: " + task.configKey()));
        ExcelImportHandler handler = handlers.get(config.importHandlerCode());
        if (ObjectUtil.isNull(handler)) {
            throw new IllegalStateException("导入处理器未注册: " + config.importHandlerCode());
        }
        List<ExcelColumnConfig> columnConfigs =
                columnStore.listByConfigId(task.tenantId(), config.id());
        if (ObjectUtil.isEmpty(columnConfigs)) {
            throw new IllegalStateException("导入配置缺列定义: " + task.configKey());
        }
        List<ExcelColumnDefinition> columns = columnConfigs.stream().map(this::toColumnDefinition).toList();
        List<ExcelImportRule> rules = columnConfigs.stream().map(this::toImportRule).toList();
        return new ImportChain(columns, rules, handler);
    }

    /**
     * 列配置→导出列模型（三用途同源之导出面）。
     */
    private ExcelColumnDefinition toColumnDefinition(ExcelColumnConfig config) {
        return new ExcelColumnDefinition(config.fieldName(), config.columnName(),
                config.columnType(), config.width(), config.orderNum(), config.dateFormat(),
                config.numberFormat(), config.dictType(), config.maskType(), config.permissionCode());
    }

    /**
     * 列配置→导入规则（三用途同源之校验/模板面）。
     */
    private ExcelImportRule toImportRule(ExcelColumnConfig config) {
        return ExcelImportRule.builder()
                .fieldName(config.fieldName())
                .required(config.required())
                .regex(config.regex())
                .minLength(config.minLength())
                .maxLength(config.maxLength())
                .example(config.exampleValue())
                .description(config.description())
                .build();
    }

    private void deleteQuietly(@Nullable Path path) {
        if (ObjectUtil.isNull(path)) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (java.io.IOException e) {
            log.warn("[scorpio][excel] 临时文件清理失败（OS 重启自清）: {}", path);
        }
    }

    /**
     * IMPORT 配置链产物。
     */
    private record ImportChain(List<ExcelColumnDefinition> columns,
                               List<ExcelImportRule> rules,
                               ExcelImportHandler handler) {
    }

    /**
     * 执行结果（终态判定四件）。
     */
    private record TaskOutcome(long success, long failed, @Nullable String errorMessage,
                               boolean canceled) {
    }
}
