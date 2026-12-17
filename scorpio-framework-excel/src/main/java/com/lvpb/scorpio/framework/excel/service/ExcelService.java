package com.lvpb.scorpio.framework.excel.service;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.annotation.ExcelExport;
import com.lvpb.scorpio.framework.excel.config.ExcelProfileSupport;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelProperties;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.engine.ExcelCellFormatter;
import com.lvpb.scorpio.framework.excel.engine.FesodStreamReader;
import com.lvpb.scorpio.framework.excel.engine.FesodStreamWriter;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportContext;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportHandler;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportRow;
import com.lvpb.scorpio.framework.excel.spi.ExcelRowError;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskCanceledException;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskProgressListener;
import com.lvpb.scorpio.framework.excel.template.ExcelTemplateGenerator;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import com.lvpb.scorpio.framework.excel.validate.ExcelValidationKernel;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 同步导入导出门面。主写出是 {@link #write(OutputStream, List, Iterator, String)}。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class ExcelService {

    private final ScorpioExcelProperties properties;
    private final ExcelFileChannel fileChannel;
    private final ExcelCellFormatter formatter;
    private final ExcelValidationKernel validationKernel;
    private final ExcelTemplateGenerator templateGenerator;

    /**
     * @param properties        配置
     * @param fileChannel       产物通道（同步写出本身不使用它）
     * @param formatter         单元格格式化
     * @param validationKernel  行校验
     * @param templateGenerator 模板
     */
    public ExcelService(ScorpioExcelProperties properties, ExcelFileChannel fileChannel,
                        ExcelCellFormatter formatter, ExcelValidationKernel validationKernel,
                        ExcelTemplateGenerator templateGenerator) {
        this.properties = properties;
        this.fileChannel = fileChannel;
        this.formatter = formatter;
        this.validationKernel = validationKernel;
        this.templateGenerator = templateGenerator;
    }

    /**
     * 按列定义把行迭代器写到输出流。超过同步阈值或导出行硬顶即失败，不截断成功返回。
     *
     * @param out       输出流
     * @param columns   列
     * @param rows      行（键为字段名）
     * @param sheetName sheet 名
     */
    public void write(OutputStream out, List<ExcelColumnDefinition> columns,
                      Iterator<Map<String, Object>> rows, @Nullable String sheetName) {
        if ((Objects.isNull(columns) || columns.isEmpty())) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMNS_REQUIRED);
        }
        if (Objects.isNull(rows)) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMNS_REQUIRED, "导出行迭代器为空");
        }
        int maxExport = Math.max(properties.getMaxExportRows(), 1);
        int syncLimit = Math.max(properties.getSyncExportRowThreshold(), 1);
        try (FesodStreamWriter writer = openWriter(out, sheetName, columns)) {
            long count = 0;
            while (rows.hasNext()) {
                Map<String, Object> row = rows.next();
                count++;
                if (count > maxExport) {
                    throw new FrameworkException(ExcelReason.EXCEL_EXPORT_ROW_LIMIT_EXCEEDED,
                            "导出行数超过上限 " + maxExport + "——请调大 scorpio.excel.max-export-rows");
                }
                if (count > syncLimit) {
                    throw new FrameworkException(ExcelReason.EXCEL_SYNC_EXPORT_LIMIT,
                            "同步导出超过 " + syncLimit
                                    + " 行——请调大 scorpio.excel.sync-export-row-threshold，或改用 profile=task");
                }
                writer.writeRow(row);
            }
            writer.finish();
        }
    }

    /**
     * 按注解把对象列表写到输出流。
     *
     * @param out     输出流
     * @param rowType 带 {@link com.lvpb.scorpio.framework.excel.annotation.ExcelColumn} 的类型
     * @param rows    行对象
     */
    public void write(OutputStream out, Class<?> rowType, List<?> rows) {
        List<ExcelColumnDefinition> columns = FesodStreamWriter.resolveColumns(rowType);
        ExcelExport annotation = rowType.getAnnotation(ExcelExport.class);
        String sheetName = Objects.isNull(annotation) ? rowType.getSimpleName() : annotation.sheetName();
        List<?> data = Objects.isNull(rows) ? List.of() : rows;
        write(out, columns, data.stream().map(row -> toRowMap(row, columns)).iterator(),
                (!StringUtils.hasText(sheetName) ? rowType.getSimpleName() : sheetName));
    }

    /**
     * 打开流式 writer。任务导出用它自行控行数，不套同步阈值。
     *
     * @param out       输出流
     * @param sheetName sheet 名
     * @param columns   列
     * @return writer（调用方 finish / close）
     */
    public FesodStreamWriter openWriter(OutputStream out, @Nullable String sheetName,
                                        List<ExcelColumnDefinition> columns) {
        return new FesodStreamWriter(out, sheetName, columns, formatter);
    }

    /**
     * 按表头名导入。
     *
     * @param inputStream Excel 流
     * @param columns     列
     * @param handler     处理器实例（同步链直接传入）
     * @return 导入结果
     */
    public ImportResult importData(InputStream inputStream, List<ExcelColumnDefinition> columns,
                                   ExcelImportHandler handler) {
        return importData(inputStream, columns, List.of(), handler, Map.of(), null, null);
    }

    /**
     * 按表头名导入。
     *
     * @param inputStream Excel 流
     * @param columns     列
     * @param rules       规则
     * @param handler     处理器
     * @param params      业务参数
     * @return 导入结果
     */
    public ImportResult importData(InputStream inputStream, List<ExcelColumnDefinition> columns,
                                   List<ExcelImportRule> rules, ExcelImportHandler handler,
                                   @Nullable Map<String, Object> params) {
        return importData(inputStream, columns, rules, handler, params, null, null);
    }

    /**
     * 按表头名导入。无租户时上下文租户为 null。取消在批次刷出之后生效。
     *
     * @param inputStream Excel 流
     * @param columns     列
     * @param rules       规则
     * @param handler     处理器
     * @param params      业务参数
     * @param taskId 任务号；同步为 null
     * @param progress    进度；同步可为 null
     * @return 导入结果
     */
    public ImportResult importData(InputStream inputStream, List<ExcelColumnDefinition> columns,
                                   @Nullable List<ExcelImportRule> rules, ExcelImportHandler handler,
                                   @Nullable Map<String, Object> params, @Nullable String taskId,
                                   @Nullable ExcelTaskProgressListener progress) {
        if ((Objects.isNull(columns) || columns.isEmpty())) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMNS_REQUIRED);
        }
        if (Objects.isNull(handler)) {
            throw new FrameworkException(ExcelReason.EXCEL_IMPORT_HANDLER_NOT_FOUND, "导入处理器为空");
        }
        Map<String, Object> safeParams = Objects.isNull(params) ? Map.of() : params;
        ExcelImportContext context = new ExcelImportContext(
                TenantContext.getTenantId(), UserContext.getUserId(), taskId, safeParams);
        ImportSummary summary = new ImportSummary();
        int batchSize = Math.max(properties.getBatchImportSize(), 1);
        int maxRows = Math.max(properties.getMaxImportRows(), 1);
        String unknown = ExcelProfileSupport.normalizeUnknownStrategy(properties.getUnknownColumnStrategy());
        List<ExcelImportRow> batch = new ArrayList<>(batchSize);
        List<ExcelImportRule> safeRules = Objects.isNull(rules) ? List.of() : rules;
        ExcelTaskProgressListener safeProgress = Objects.isNull(progress) ? ExcelTaskProgressListener.NOOP : progress;
        FesodStreamReader.read(inputStream, columns, unknown, maxRows, (rowIndex, row) -> {
            summary.total++;
            List<ExcelRowError> rowErrors = validationKernel.validateRow(rowIndex, row, columns, safeRules);
            if (!rowErrors.isEmpty()) {
                summary.failed++;
                summary.errors.addAll(rowErrors);
                return;
            }
            batch.add(new ExcelImportRow(rowIndex, row));
            if (batch.size() >= batchSize) {
                flushBatch(context, handler, batch, summary);
                safeProgress.onSegment(summary.total, summary.success, summary.failed);
                if (safeProgress.isCanceled()) {
                    throw new ExcelTaskCanceledException();
                }
            }
        });
        if (!batch.isEmpty()) {
            flushBatch(context, handler, batch, summary);
            safeProgress.onSegment(summary.total, summary.success, summary.failed);
            if (safeProgress.isCanceled()) {
                throw new ExcelTaskCanceledException();
            }
        }
        return new ImportResult(summary.total, summary.success, summary.failed, List.copyOf(summary.errors));
    }

    /**
     * 生成只有表头的导入模板。必填列名带 *，没有示例行。
     *
     * @param columns   列
     * @param rules     规则
     * @param sheetName sheet 名
     * @return xlsx 字节
     */
    public byte[] generateTemplate(List<ExcelColumnDefinition> columns, List<ExcelImportRule> rules,
                                   String sheetName) {
        return templateGenerator.generate(columns, rules, sheetName);
    }

    /**
     * 错误报告上传到文件通道。
     *
     * @param errors       错误行
     * @param templateName 命名锚
     * @return 文件号
     */
    public String publishErrorReport(List<ExcelRowError> errors, String templateName) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<ExcelColumnDefinition> columns = List.of(
                ExcelColumnDefinition.text("行号", "行号"),
                ExcelColumnDefinition.text("字段", "字段"),
                ExcelColumnDefinition.text("原因", "原因"));
        int maxExport = Math.max(properties.getMaxExportRows(), 1);
        try (FesodStreamWriter writer = openWriter(out, "导入错误报告", columns)) {
            long count = 0;
            for (ExcelRowError error : errors) {
                count++;
                if (count > maxExport) {
                    throw new FrameworkException(ExcelReason.EXCEL_EXPORT_ROW_LIMIT_EXCEEDED,
                            "错误报告超过上限 " + maxExport + "——请调大 scorpio.excel.max-export-rows");
                }
                Map<String, Object> row = new HashMap<>();
                row.put("行号", String.valueOf(error.rowIndex()));
                row.put("字段", (Objects.isNull(error.fieldName()) ? "" : error.fieldName()));
                row.put("原因", (Objects.isNull(error.message()) ? "" : error.message()));
                writer.writeRow(row);
            }
            writer.finish();
        }
        return fileChannel.publishArtifact(new ByteArrayInputStream(out.toByteArray()),
                "错误报告-" + (Objects.isNull(templateName) ? "" : templateName) + ".xlsx",
                ExcelConstants.XLSX_MEDIA_TYPE);
    }

    private void flushBatch(ExcelImportContext context, ExcelImportHandler handler,
                            List<ExcelImportRow> batch, ImportSummary summary) {
        try {
            List<ExcelRowError> errors = handler.handle(context, List.copyOf(batch));
            if (Objects.isNull(errors) || errors.isEmpty()) {
                summary.success += batch.size();
            } else {
                int failedInBatch = Math.min(errors.size(), batch.size());
                summary.failed += failedInBatch;
                summary.success += batch.size() - failedInBatch;
                summary.errors.addAll(errors);
            }
        } catch (RuntimeException ex) {
            summary.failed += batch.size();
            summary.errors.add(new ExcelRowError(batch.getFirst().rowIndex(), null,
                    "批次处理异常: " + ex.getClass().getSimpleName()));
            log.error("[scorpio][excel] 导入批次异常（行 {} 起 {} 行）: {}",
                    batch.getFirst().rowIndex(), batch.size(), ex.getMessage());
            if (ex instanceof FrameworkException || ex instanceof ExcelTaskCanceledException) {
                batch.clear();
                throw ex;
            }
        }
        batch.clear();
    }

    private Map<String, Object> toRowMap(Object row, List<ExcelColumnDefinition> columns) {
        Map<String, Object> map = new HashMap<>();
        if (Objects.isNull(row)) {
            return map;
        }
        for (ExcelColumnDefinition column : columns) {
            Field field = findField(row.getClass(), column.fieldName());
            if (Objects.isNull(field)) {
                map.put(column.fieldName(), null);
                continue;
            }
            try {
                field.setAccessible(true);
                map.put(column.fieldName(), field.get(row));
            } catch (ReflectiveOperationException ex) {
                map.put(column.fieldName(), null);
            }
        }
        return map;
    }

    private static @Nullable Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (Objects.nonNull(current) && current != Object.class) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ex) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static final class ImportSummary {
        long total;
        long success;
        long failed;
        final List<ExcelRowError> errors = new ArrayList<>();
    }

    /**
     * 导入结果。
     *
     * @param total   读到的数据行
     * @param success 成功行
     * @param failed  失败行
     * @param errors  错误明细
     * @author lvpb
     * @since 2026-12-02
     */
    public record ImportResult(long total, long success, long failed, List<ExcelRowError> errors) {
    }
}
