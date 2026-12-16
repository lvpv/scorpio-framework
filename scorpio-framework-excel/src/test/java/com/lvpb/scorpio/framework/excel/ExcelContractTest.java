package com.lvpb.scorpio.framework.excel;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.annotation.ExcelColumn;
import com.lvpb.scorpio.framework.excel.config.ExcelProfileSupport;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelAutoConfiguration;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelCryptoBridgeConfiguration;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelFileBridgeConfiguration;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelLegacyKeyConfiguration;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelProperties;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.engine.ExcelCellFormatter;
import com.lvpb.scorpio.framework.excel.engine.ExcelFormulaGuard;
import com.lvpb.scorpio.framework.excel.engine.FesodStreamWriter;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.service.ExcelService;
import com.lvpb.scorpio.framework.excel.service.ExcelTaskService;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDataSource;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportContext;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportHandler;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportRow;
import com.lvpb.scorpio.framework.excel.spi.ExcelQueryContext;
import com.lvpb.scorpio.framework.excel.spi.ExcelRowError;
import com.lvpb.scorpio.framework.excel.spi.ExcelRowSink;
import com.lvpb.scorpio.framework.excel.spi.FileServiceExcelChannel;
import com.lvpb.scorpio.framework.excel.spi.SyncOnlyExcelFileChannel;
import com.lvpb.scorpio.framework.excel.store.ExcelSnapshots;
import com.lvpb.scorpio.framework.excel.store.ExcelTask;
import com.lvpb.scorpio.framework.excel.store.ExcelTaskStore;
import com.lvpb.scorpio.framework.excel.store.InMemoryExcelTaskStore;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskCanceledException;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskProgressListener;
import com.lvpb.scorpio.framework.excel.template.ExcelTemplateGenerator;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import com.lvpb.scorpio.framework.excel.validate.ExcelValidationKernel;
import com.lvpb.scorpio.framework.file.service.FileService;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/**
 * excel 契约：同步写出、表头绑定、模板可导回、无租户、脱敏失败、长整型、废弃键、任务快照。
 */
class ExcelContractTest {

    private static final String LONG_NUMBER = "9007199254740993";

    @AfterEach
    void clearContexts() {
        TenantContext.clear();
        UserContext.clear();
    }

    @Test
    void syncWriteRoundTripsWithoutCryptoOrFile() throws IOException {
        ExcelService service = service(new ScorpioExcelProperties(), null);
        List<ExcelColumnDefinition> columns = List.of(
                ExcelColumnDefinition.text("name", "姓名"),
                ExcelColumnDefinition.text("note", "备注"));
        byte[] xlsx = write(service, columns, List.of(row("name", "张三", "note", "hello")));

        CollectingHandler handler = new CollectingHandler("sync");
        ExcelService.ImportResult result = service.importData(new ByteArrayInputStream(xlsx), columns, handler);

        assertThat(result.success()).isEqualTo(1);
        assertThat(handler.rows).hasSize(1);
        assertThat(handler.rows.getFirst().getString("name")).isEqualTo("张三");
        assertThat(handler.rows.getFirst().getString("note")).isEqualTo("hello");
    }

    @Test
    void shuffledHeadersBindByName() throws IOException {
        ExcelService service = service(new ScorpioExcelProperties(), null);
        List<ExcelColumnDefinition> written = List.of(
                ExcelColumnDefinition.text("city", "城市"),
                ExcelColumnDefinition.text("name", "姓名"));
        byte[] xlsx = write(service, written, List.of(row("city", "杭州", "name", "安")));

        List<ExcelColumnDefinition> read = List.of(
                ExcelColumnDefinition.text("name", "姓名"),
                ExcelColumnDefinition.text("city", "城市"));
        CollectingHandler handler = new CollectingHandler("shuffle");
        service.importData(new ByteArrayInputStream(xlsx), read, handler);

        assertThat(handler.rows).hasSize(1);
        assertThat(handler.rows.getFirst().getString("name")).isEqualTo("安");
        assertThat(handler.rows.getFirst().getString("city")).isEqualTo("杭州");
    }

    @Test
    void templateThenOneDataRowImportsOnlyThatRow() throws IOException {
        ExcelService service = service(new ScorpioExcelProperties(), null);
        List<ExcelColumnDefinition> columns = List.of(
                ExcelColumnDefinition.text("name", "姓名"),
                ExcelColumnDefinition.text("code", "编码"));
        List<ExcelImportRule> rules = List.of(
                ExcelImportRule.builder().fieldName("name").build(),
                ExcelImportRule.builder().fieldName("code").required(true).build());
        byte[] template = service.generateTemplate(columns, rules, "导入模板");

        byte[] filled;
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(template))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("姓名");
            assertThat(sheet.getRow(0).getCell(1).getStringCellValue()).isEqualTo("编码*");
            assertThat(sheet.getRow(1)).isNull();
            Row data = sheet.createRow(1);
            data.createCell(0).setCellValue("张三");
            data.createCell(1).setCellValue("C-01");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            filled = out.toByteArray();
        }

        CollectingHandler handler = new CollectingHandler("tpl");
        ExcelService.ImportResult result = service.importData(
                new ByteArrayInputStream(filled), columns, rules, handler, Map.of());

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.failed()).isZero();
        assertThat(handler.rows).hasSize(1);
        assertThat(handler.rows.getFirst().getString("name")).isEqualTo("张三");
        assertThat(handler.rows.getFirst().getString("code")).isEqualTo("C-01");
    }

    @Test
    void absentTenantStaysNull() throws IOException {
        TenantContext.clear();
        ExcelService service = service(new ScorpioExcelProperties(), null);
        List<ExcelColumnDefinition> columns = List.of(ExcelColumnDefinition.text("name", "姓名"));
        byte[] xlsx = write(service, columns, List.of(row("name", "张三")));
        CollectingHandler handler = new CollectingHandler("tenant");

        service.importData(new ByteArrayInputStream(xlsx), columns, handler);

        assertThat(handler.contexts).hasSize(1);
        assertThat(handler.contexts.getFirst().tenantId()).isNull();
    }

    @Test
    void maskWithoutDesensitizeServiceFails() {
        ExcelService service = service(new ScorpioExcelProperties(), null);
        List<ExcelColumnDefinition> columns = List.of(ExcelColumnDefinition.masked("phone", "手机", "PHONE"));

        assertThatThrownBy(() -> write(service, columns, List.of(row("phone", "13800000000"))))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(ExcelReason.EXCEL_MASK_REQUIRED);
    }

    @Test
    void longIntegersRoundTripAsText() throws IOException {
        ExcelService service = service(new ScorpioExcelProperties(), null);
        IdRow annotated = new IdRow();
        annotated.id = new BigInteger(LONG_NUMBER).longValue();
        ByteArrayOutputStream annotatedOut = new ByteArrayOutputStream();
        service.write(annotatedOut, IdRow.class, List.of(annotated));
        assertTextCell(annotatedOut.toByteArray(), 0, LONG_NUMBER);

        List<ExcelColumnDefinition> columns = List.of(
                ExcelColumnDefinition.longText("id", "编号"),
                ExcelColumnDefinition.of("big", "大数", ExcelColumnDefinition.TYPE_NUMBER));
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", Long.valueOf(LONG_NUMBER));
        row.put("big", new BigInteger(LONG_NUMBER));
        byte[] xlsx = write(service, columns, List.of(row));
        assertTextCell(xlsx, 0, LONG_NUMBER);
        assertTextCell(xlsx, 1, LONG_NUMBER);

        CollectingHandler handler = new CollectingHandler("long");
        service.importData(new ByteArrayInputStream(xlsx), columns, handler);
        assertThat(handler.rows.getFirst().getString("id")).isEqualTo(LONG_NUMBER);
        assertThat(handler.rows.getFirst().getString("big")).isEqualTo(LONG_NUMBER);
    }

    @Test
    void formulaGuardQuotesAfterLeadingWhitespace() throws IOException {
        assertThat(ExcelFormulaGuard.guard("  =1+1")).isEqualTo("'  =1+1");
        assertThat(ExcelFormulaGuard.guard("\t@cmd")).isEqualTo("'\t@cmd");
        assertThat(ExcelFormulaGuard.guard(" +1")).isEqualTo("' +1");
        assertThat(ExcelFormulaGuard.guard("safe")).isEqualTo("safe");

        ExcelService service = service(new ScorpioExcelProperties(), null);
        List<ExcelColumnDefinition> columns = List.of(ExcelColumnDefinition.text("note", "备注"));
        byte[] xlsx = write(service, columns, List.of(row("note", "  =1+1")));
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(xlsx))) {
            assertThat(workbook.getSheetAt(0).getRow(1).getCell(0).getStringCellValue()).isEqualTo("'  =1+1");
        }
    }

    @Test
    void dictAcceptsLabelOrStoredValue() throws IOException {
        ExcelDictProvider dict = dictType -> Map.of("男", "1", "女", "2");
        ExcelService service = service(new ScorpioExcelProperties(), dict);
        List<ExcelColumnDefinition> columns = List.of(ExcelColumnDefinition.dict("gender", "性别", "gender"));
        byte[] xlsx = write(service, columns, List.of(
                row("gender", "男"),
                row("gender", "2"),
                row("gender", "未知")));
        CollectingHandler handler = new CollectingHandler("dict");

        ExcelService.ImportResult result = service.importData(new ByteArrayInputStream(xlsx), columns, handler);

        assertThat(handler.rows).extracting(row -> row.getString("gender")).containsExactly("1", "2");
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.errors()).extracting(ExcelRowError::message).contains("值不在字典范围内");
    }

    @Test
    void unknownColumnStrategyIgnoreOrError() throws IOException {
        ExcelService service = service(new ScorpioExcelProperties(), null);
        List<ExcelColumnDefinition> written = List.of(
                ExcelColumnDefinition.text("name", "姓名"),
                ExcelColumnDefinition.text("extra", "多余"));
        byte[] xlsx = write(service, written, List.of(row("name", "张三", "extra", "忽略")));

        ScorpioExcelProperties ignore = new ScorpioExcelProperties();
        ignore.setUnknownColumnStrategy("ignore");
        CollectingHandler ignored = new CollectingHandler("ignore");
        service(ignore, null).importData(new ByteArrayInputStream(xlsx),
                List.of(ExcelColumnDefinition.text("name", "姓名")), ignored);
        assertThat(ignored.rows.getFirst().getString("name")).isEqualTo("张三");

        ScorpioExcelProperties error = new ScorpioExcelProperties();
        error.setUnknownColumnStrategy("error");
        assertThatThrownBy(() -> service(error, null).importData(new ByteArrayInputStream(xlsx),
                List.of(ExcelColumnDefinition.text("name", "姓名")), new CollectingHandler("error")))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(ExcelReason.EXCEL_HEADER_MISMATCH);
    }

    @Test
    void importCancelStopsAtBatchBoundary() throws IOException {
        ScorpioExcelProperties properties = new ScorpioExcelProperties();
        properties.setBatchImportSize(2);
        ExcelService service = service(properties, null);
        List<ExcelColumnDefinition> columns = List.of(ExcelColumnDefinition.text("name", "姓名"));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            rows.add(row("name", "r" + i));
        }
        byte[] xlsx = write(service, columns, rows);
        CollectingHandler handler = new CollectingHandler("cancel");
        ExcelTaskProgressListener listener = new ExcelTaskProgressListener() {
            private int segments;

            @Override
            public void onSegment(long processed, long success, long failed) {
                segments++;
            }

            @Override
            public boolean isCanceled() {
                return segments >= 1;
            }
        };

        assertThatThrownBy(() -> service.importData(new ByteArrayInputStream(xlsx), columns, List.of(),
                handler, Map.of(), null, listener))
                .isInstanceOf(ExcelTaskCanceledException.class);
        assertThat(handler.rows).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "scorpio.excel.mask-enabled",
            "scorpio.excel.permission-enabled",
            "scorpio.excel.batch-import-enabled",
            "scorpio.excel.simple-mode",
            "scorpio.excel.endpoint-enabled"
    })
    void legacyKeyFailsStartup(String key) {
        runner(key + "=true").run(context -> {
            assertThat(context).hasFailed();
            assertThat(frameworkCause(context.getStartupFailure()).getReason())
                    .isEqualTo(ExcelReason.EXCEL_LEGACY_KEY_FORBIDDEN);
        });
    }

    @Test
    void legacyKeyFailsEvenWhenModuleDisabled() {
        runner("scorpio.excel.enabled=false", "scorpio.excel.mask-enabled=true").run(context -> {
            assertThat(context).hasFailed();
            assertThat(frameworkCause(context.getStartupFailure()).getReason())
                    .isEqualTo(ExcelReason.EXCEL_LEGACY_KEY_FORBIDDEN);
        });
    }

    @Test
    void disabledModuleDoesNotAssemble() {
        runner("scorpio.excel.enabled=false").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(ExcelService.class);
            assertThat(context).doesNotHaveBean(ExcelTaskService.class);
        });
    }

    @Test
    void syncProfileDoesNotStartTaskMachinery() {
        runner().run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ExcelService.class);
            assertThat(context).doesNotHaveBean(ExcelTaskService.class);
            assertThat(context).doesNotHaveBean(ExcelTaskStore.class);
            assertThat(context).doesNotHaveBean(ExecutorService.class);
            assertThat(context.getBean(ScorpioExcelAutoConfiguration.class).isRunning()).isFalse();
        });
    }

    @Test
    void invalidProfileFailsStartup() {
        runner("scorpio.excel.profile=batch").run(context -> {
            assertThat(context).hasFailed();
            assertThat(frameworkCause(context.getStartupFailure()).getReason())
                    .isEqualTo(ExcelReason.EXCEL_PROFILE_INVALID);
        });
    }

    @Test
    void duplicateHandlerCodeFailsStartup() {
        runner()
                .withBean("handlerA", ExcelImportHandler.class, () -> new CollectingHandler("same"))
                .withBean("handlerB", ExcelImportHandler.class, () -> new CollectingHandler("same"))
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(frameworkCause(context.getStartupFailure()).getReason())
                            .isEqualTo(ExcelReason.EXCEL_DUPLICATE_HANDLER);
                });
    }

    @Test
    void taskWithoutChannelFailsWithChannelReason() {
        runner("scorpio.excel.profile=task")
                .withBean("scorpioExcelTaskWorkerPool", ExecutorService.class, DirectExecutor::new)
                .run(context -> {
                    assertThat(context).hasFailed();
                    FrameworkException failure = frameworkCause(context.getStartupFailure());
                    assertThat(failure.getReason()).isEqualTo(ExcelReason.EXCEL_FILE_CHANNEL_REQUIRED);
                    assertThat(failure.getReason()).isNotEqualTo(ExcelReason.EXCEL_TASK_STORE_REQUIRED);
                });
    }

    @Test
    void syncOnlyChannelRejectsArtifactsWithChannelReason() {
        SyncOnlyExcelFileChannel channel = new SyncOnlyExcelFileChannel();
        assertThat(channel.supportsTaskArtifacts()).isFalse();
        assertThatThrownBy(() -> channel.publishArtifact(new ByteArrayInputStream(new byte[0]), "a.xlsx", "text/plain"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(ExcelReason.EXCEL_FILE_CHANNEL_REQUIRED);
        assertThatThrownBy(() -> ExcelProfileSupport.requireTaskRuntime(null, new MemoryChannel()))
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(ExcelReason.EXCEL_TASK_STORE_REQUIRED);
        assertThatThrownBy(() -> ExcelProfileSupport.requireTaskRuntime(new InMemoryExcelTaskStore(), channel))
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(ExcelReason.EXCEL_FILE_CHANNEL_REQUIRED);
    }

    @Test
    void taskFileBridgeRequiresLibraryOrOps() {
        FileService fileService = mock(FileService.class);
        ScorpioExcelFileBridgeConfiguration bridge = new ScorpioExcelFileBridgeConfiguration();
        assertThatThrownBy(() -> bridge.fileServiceExcelChannel(fileService, env("task", "path")))
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(ExcelReason.EXCEL_FILE_PROFILE_REQUIRED);
        assertThat(bridge.fileServiceExcelChannel(fileService, env("task", "library")))
                .isInstanceOf(FileServiceExcelChannel.class);
        assertThat(bridge.fileServiceExcelChannel(fileService, env("TASK", "ops")))
                .isInstanceOf(FileServiceExcelChannel.class);
        assertThat(bridge.fileServiceExcelChannel(fileService, env("sync", "path")))
                .isInstanceOf(FileServiceExcelChannel.class);
    }

    @Test
    void columnSnapshotRoundTrips() {
        List<ExcelColumnDefinition> columns = List.of(ExcelColumnDefinition.longText("id", "编号"));
        assertThat(ExcelSnapshots.columns(ExcelSnapshots.columnsJson(columns))).containsExactlyElementsOf(columns);
        ExcelImportRule rule = ExcelImportRule.builder().fieldName("code").required(true).example("C-01").build();
        List<ExcelImportRule> rules = ExcelSnapshots.rules(ExcelSnapshots.rulesJson(List.of(rule)));
        assertThat(rules).hasSize(1);
        assertThat(rules.getFirst().fieldName()).isEqualTo("code");
        assertThat(rules.getFirst().required()).isTrue();
    }

    @Test
    void taskInMemoryStoreRunsExportFromColumnSnapshot() throws IOException {
        MemoryChannel channel = new MemoryChannel();
        runner("scorpio.excel.profile=task")
                .withBean(ExcelFileChannel.class, () -> channel)
                .withBean("scorpioExcelTaskWorkerPool", ExecutorService.class, DirectExecutor::new)
                .withBean(ExcelDataSource.class, SnapshotSource::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(InMemoryExcelTaskStore.class);
                    ExcelTaskService tasks = context.getBean(ExcelTaskService.class);
                    String taskId = tasks.submitExport(3L, 8L, "people",
                            List.of(ExcelColumnDefinition.text("name", "姓名")),
                            Map.of("q", "1"), "人员", "人员表");
                    ExcelTask task = tasks.getTask(3L, 8L, taskId);
                    assertThat(task.status()).isEqualTo(ExcelConstants.TASK_SUCCESS);
                    assertThat(task.tenantId()).isEqualTo(3L);
                    assertThat(task.bindingCode()).isEqualTo("people");
                    assertThat(task.processedCount()).isEqualTo(1);
                    assertThat(task.columnsJson()).contains("姓名").doesNotContain("不该出现");
                    assertThatThrownBy(() -> tasks.getTask(3L, 9L, taskId))
                            .extracting(ex -> ((FrameworkException) ex).getReason())
                            .isEqualTo(ExcelReason.EXCEL_TASK_NOT_FOUND);
                    byte[] xlsx = channel.files.get(task.resultFileId());
                    try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(xlsx))) {
                        Sheet sheet = workbook.getSheetAt(0);
                        assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("姓名");
                        assertThat(sheet.getRow(0).getLastCellNum()).isEqualTo((short) 1);
                        assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("张三");
                    }
                });
    }

    @Test
    void exportLimitUsesAcceptedRowCount() {
        MemoryChannel channel = new MemoryChannel();
        runner("scorpio.excel.profile=task", "scorpio.excel.max-export-rows=2")
                .withBean(ExcelFileChannel.class, () -> channel)
                .withBean("scorpioExcelTaskWorkerPool", ExecutorService.class, DirectExecutor::new)
                .withBean(ExcelDataSource.class, () -> writingSource("flood", 10))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    ExcelTaskService tasks = context.getBean(ExcelTaskService.class);
                    String taskId = tasks.submitExport(3L, 8L, "flood",
                            List.of(ExcelColumnDefinition.text("name", "姓名")), Map.of(), null, null);
                    ExcelTask task = tasks.getTask(3L, 8L, taskId);
                    assertThat(task.status()).isEqualTo(ExcelConstants.TASK_FAILED);
                    assertThat(task.processedCount()).isEqualTo(2);
                    assertThat(task.errorMessage()).contains("上限");
                    assertThat(channel.files).isEmpty();
                });
    }

    @Test
    void exportCancelTakesEffectAtBatchBoundary() {
        MemoryChannel channel = new MemoryChannel();
        runner("scorpio.excel.profile=task", "scorpio.excel.batch-import-size=2", "scorpio.excel.max-export-rows=100")
                .withBean(ExcelFileChannel.class, () -> channel)
                .withBean("scorpioExcelTaskWorkerPool", ExecutorService.class, DirectExecutor::new)
                .withBean(ExcelTaskStore.class, () -> new CancelWhenProcessed(2))
                .withBean(ExcelDataSource.class, () -> writingSource("pages", 6))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    ExcelTaskService tasks = context.getBean(ExcelTaskService.class);
                    String taskId = tasks.submitExport(3L, 8L, "pages",
                            List.of(ExcelColumnDefinition.text("name", "姓名")), Map.of(), null, null);
                    ExcelTask task = tasks.getTask(3L, 8L, taskId);
                    assertThat(task.status()).isEqualTo(ExcelConstants.TASK_CANCELED);
                    assertThat(task.processedCount()).isEqualTo(2);
                });
    }

    @Test
    void nullTenantIsNotStoredAsOneAndExpiredTasksAreMarked() {
        InMemoryExcelTaskStore store = new InMemoryExcelTaskStore();
        ExcelTask pending = ExcelTask.pending(null, "none", ExcelConstants.TASK_TYPE_IMPORT, "h",
                "[]", "[]", null, null, null, "{}", null, LocalDateTime.now().plusHours(1));
        store.insert(pending);
        assertThat(store.findByTaskId(null, "none")).isPresent();
        assertThat(store.findByTaskId(1L, "none")).isEmpty();

        ExcelTask expired = ExcelTask.pending(3L, "old", ExcelConstants.TASK_TYPE_EXPORT, "d",
                "[]", "[]", null, null, 8L, "{}", null, LocalDateTime.now().minusHours(1));
        store.insert(expired);
        assertThat(store.claimRunning(3L, "old")).isTrue();
        store.markFinal(3L, "old", ExcelConstants.TASK_SUCCESS, null);
        assertThat(store.listExpired(LocalDateTime.now(), 10)).extracting(ExcelTask::taskId).contains("old");
        store.markExpired(3L, "old");
        assertThat(store.findByTaskId(3L, "old").orElseThrow().status()).isEqualTo(ExcelConstants.TASK_EXPIRED);
    }

    @Test
    void alwaysLoadedTypesDoNotReferenceDesensitizeService() throws IOException {
        String cryptoType = "com/lvpb/scorpio/framework/crypto/desensitize/DesensitizeService";
        assertThat(classBytes(ExcelCellFormatter.class)).doesNotContain(cryptoType);
        assertThat(classBytes(ExcelService.class)).doesNotContain(cryptoType);
        assertThat(classBytes(ScorpioExcelAutoConfiguration.class)).doesNotContain(cryptoType);
        assertThat(classBytes(FesodStreamWriter.class)).doesNotContain(cryptoType);
        assertThat(classBytes(ExcelValidationKernel.class)).doesNotContain(cryptoType);
        assertThat(classBytes(ScorpioExcelCryptoBridgeConfiguration.class)).contains("DesensitizeService");
    }

    @Test
    void annotatedLongFieldIsTextColumn() {
        List<ExcelColumnDefinition> columns = FesodStreamWriter.resolveColumns(IdRow.class);
        assertThat(columns).hasSize(1);
        assertThat(columns.getFirst().longText()).isTrue();
        assertThat(columns.getFirst().columnType()).isEqualTo(ExcelColumnDefinition.TYPE_TEXT);
    }

    private static ApplicationContextRunner runner(String... properties) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(
                        ScorpioExcelLegacyKeyConfiguration.class,
                        ScorpioExcelCryptoBridgeConfiguration.class,
                        ScorpioExcelFileBridgeConfiguration.class,
                        ScorpioExcelAutoConfiguration.class))
                .withPropertyValues(properties);
    }

    private static ExcelService service(ScorpioExcelProperties properties, ExcelDictProvider dict) {
        return new ExcelService(properties, new SyncOnlyExcelFileChannel(),
                new ExcelCellFormatter(null, dict),
                new ExcelValidationKernel(dict),
                new ExcelTemplateGenerator(dict));
    }

    private static byte[] write(ExcelService service, List<ExcelColumnDefinition> columns,
                                List<Map<String, Object>> rows) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        service.write(out, columns, rows.iterator(), "Sheet1");
        return out.toByteArray();
    }

    private static Map<String, Object> row(String... pairs) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            row.put(pairs[i], pairs[i + 1]);
        }
        return row;
    }

    private static void assertTextCell(byte[] xlsx, int column, String expected) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(xlsx))) {
            Cell cell = workbook.getSheetAt(0).getRow(1).getCell(column);
            assertThat(cell.getCellType()).isEqualTo(CellType.STRING);
            assertThat(cell.getStringCellValue()).isEqualTo(expected);
        }
    }

    private static Environment env(String excelProfile, String fileProfile) {
        return new MockEnvironment()
                .withProperty("scorpio.excel.profile", excelProfile)
                .withProperty("scorpio.file.profile", fileProfile);
    }

    private static FrameworkException frameworkCause(Throwable error) {
        Throwable cursor = error;
        while (cursor != null) {
            if (cursor instanceof FrameworkException framework) {
                return framework;
            }
            cursor = cursor.getCause();
        }
        throw new AssertionError(error);
    }

    private static String classBytes(Class<?> type) throws IOException {
        String path = type.getName().replace('.', '/') + ".class";
        try (InputStream in = type.getClassLoader().getResourceAsStream(path)) {
            assertThat(in).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    private static ExcelDataSource writingSource(String code, int rows) {
        return new ExcelDataSource() {
            @Override
            public String code() {
                return code;
            }

            @Override
            public List<ExcelColumnDefinition> definition() {
                return List.of(ExcelColumnDefinition.text("other", "不该出现"));
            }

            @Override
            public void export(ExcelQueryContext context, ExcelRowSink sink) {
                for (int i = 0; i < rows; i++) {
                    sink.write(Map.of("name", "r" + i));
                }
            }
        };
    }

    private static final class SnapshotSource implements ExcelDataSource {
        @Override
        public String code() {
            return "people";
        }

        @Override
        public List<ExcelColumnDefinition> definition() {
            return List.of(ExcelColumnDefinition.text("other", "不该出现"));
        }

        @Override
        public void export(ExcelQueryContext context, ExcelRowSink sink) {
            sink.write(Map.of("name", "张三"));
        }
    }

    private static final class CollectingHandler implements ExcelImportHandler {
        private final String code;
        private final List<ExcelImportRow> rows = new ArrayList<>();
        private final List<ExcelImportContext> contexts = new ArrayList<>();

        private CollectingHandler(String code) {
            this.code = code;
        }

        @Override
        public String code() {
            return code;
        }

        @Override
        public List<ExcelRowError> handle(ExcelImportContext context, List<ExcelImportRow> batch) {
            contexts.add(context);
            rows.addAll(batch);
            return List.of();
        }
    }

    private static final class CancelWhenProcessed extends InMemoryExcelTaskStore {
        private final long threshold;

        private CancelWhenProcessed(long threshold) {
            this.threshold = threshold;
        }

        @Override
        public synchronized void updateProgress(Long tenantId, String taskId, long totalCount,
                                                long successDelta, long failedDelta, long processedDelta) {
            super.updateProgress(tenantId, taskId, totalCount, successDelta, failedDelta, processedDelta);
            ExcelTask task = findByTaskId(tenantId, taskId).orElseThrow();
            if (task.processedCount() >= threshold) {
                requestCancel(tenantId, taskId);
            }
        }
    }

    private static final class MemoryChannel implements ExcelFileChannel {
        private final Map<String, byte[]> files = new ConcurrentHashMap<>();
        private final AtomicInteger sequence = new AtomicInteger();

        @Override
        public InputStream readSource(String fileId) {
            byte[] bytes = files.get(fileId);
            if (bytes == null) {
                throw new FrameworkException(ExcelReason.EXCEL_IO_FAILED, "文件不存在");
            }
            return new ByteArrayInputStream(bytes);
        }

        @Override
        public String publishArtifact(InputStream in, String fileName, String contentType) {
            try {
                String id = "f" + sequence.incrementAndGet();
                files.put(id, in.readAllBytes());
                return id;
            } catch (IOException ex) {
                throw new FrameworkException(ExcelReason.EXCEL_IO_FAILED, "写入失败", ex);
            }
        }

        @Override
        public String presignArtifact(String fileId, Duration ttl) {
            return "memory://" + fileId;
        }

        @Override
        public void deleteArtifact(String fileId) {
            files.remove(fileId);
        }
    }

    private static final class DirectExecutor extends AbstractExecutorService {
        private volatile boolean shutdown;

        @Override
        public void shutdown() {
            shutdown = true;
        }

        @Override
        public List<Runnable> shutdownNow() {
            shutdown = true;
            return List.of();
        }

        @Override
        public boolean isShutdown() {
            return shutdown;
        }

        @Override
        public boolean isTerminated() {
            return shutdown;
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) {
            return true;
        }

        @Override
        public void execute(Runnable command) {
            command.run();
        }
    }

    private static final class IdRow {
        @ExcelColumn(value = "编号", order = 1)
        private Long id;
    }
}
