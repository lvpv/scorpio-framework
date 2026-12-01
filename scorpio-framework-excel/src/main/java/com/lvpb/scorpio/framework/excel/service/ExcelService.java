package com.lvpb.scorpio.framework.excel.service;

import com.lvpb.scorpio.framework.excel.annotation.ExcelExport;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.config.ScorpioExcelProperties;
import com.lvpb.scorpio.framework.excel.engine.ExcelCellFormatter;
import com.lvpb.scorpio.framework.excel.engine.FesodStreamReader;
import com.lvpb.scorpio.framework.excel.engine.FesodStreamWriter;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportContext;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportHandler;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportRow;
import com.lvpb.scorpio.framework.excel.spi.ExcelRowError;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskCanceledException;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskProgressListener;
import com.lvpb.scorpio.framework.excel.template.ExcelTemplateGenerator;
import com.lvpb.scorpio.framework.excel.validate.ExcelImportRule;
import com.lvpb.scorpio.framework.excel.validate.ExcelValidationKernel;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Excel 服务门面（32 号 Q1 机制内核——业务唯一依赖面）。
 *
 * <p><b>三入口导出</b>（Q3）：迭代器 supplier（主推）/Stream/List（&lt;阈值便捷）。
 * <b>裸写入门面</b>（Q3）：newWriter 动态列场景。 <b>导入编排</b>（Q5）：流式逐行
 * →校验→批量 handler→错误收集。 <b>产物存储</b>（评审 P2-3）：导出经临时文件
 * 传 file（双内存规避）；同步导出直返流不落存（P2-4）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class ExcelService {

    private final ScorpioExcelProperties properties;
    private final ExcelFileChannel fileChannel;
    private final ExcelCellFormatter formatter;
    private final ExcelValidationKernel validationKernel;
    private final ExcelTemplateGenerator templateGenerator;

    /**
     * 构造注入。
     *
     * @param properties        配置面
     * @param fileChannel      产物通道（file 桥接或业务自定义）
     * @param formatter         格式化器（脱敏/翻译/日期）
     * @param validationKernel  导入校验内核（七层的 3~7 层）
     * @param templateGenerator 模板生成器（六件）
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

    // ==================== 导出（Q3 三入口 + 裸写入） ====================

    /**
     * 迭代器导出（主推——业务分页拉取，框架逐批写，内存恒定批次级）。
     *
     * @param iteratorSupplier 迭代器供应（每批 next 一页）
     * @param columns          列定义（注解式经 FesodStreamWriter.resolveColumns 或直给）
     * @param sheetName        sheet 名
     * @return 导出结果（字节数组——同步形态直返；fileId 为 null[同步不上传 file 评审 P2-4]）
     */
    public byte[] export(IteratorSupplier iteratorSupplier, List<ExcelColumnDefinition> columns,
                         String sheetName) {
        checkSyncRowLimit(columns);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FesodStreamWriter writer = new FesodStreamWriter(out, sheetName, columns, formatter)) {
            Iterator<Map<String, Object>> iterator = iteratorSupplier.get();
            // 本地计数（writer.written 批刷延迟 500 行——阈值与硬顶须逐行准确判定）
            long count = 0;
            while (iterator.hasNext()) {
                writer.writeRow(iterator.next());
                count++;
                // Q6 同步阈值（1 万——同步链超阈值引导走异步任务链，不偷偷转）
                if (count > properties.getSyncExportRowThreshold()) {
                    throw new FrameworkException(ExcelReason.EXCEL_SYNC_EXPORT_LIMIT);
                }
                // Q6 异步硬顶（100 万可配——显式报错不静默截断）
                if (count > properties.getMaxExportRows()) {
                    throw new FrameworkException(ExcelReason.EXCEL_EXPORT_ROW_LIMIT_EXCEEDED);
                }
            }
            writer.finish();
        }
        return out.toByteArray();
    }

    /**
     * VO 注解式导出（@ExcelExport/@ExcelColumn——静态形态便捷入口）。
     *
     * @param data  数据（List 形态——超过 syncExportRowThreshold 报错引导分流）
     * @param clazz VO 类
     * @return 导出结果
     */
    public byte[] export(List<?> data, Class<?> clazz) {
        ExcelExport annotation =
                clazz.getAnnotation(ExcelExport.class);
        String sheetName = ObjectUtil.isNull(annotation) ? clazz.getSimpleName() : annotation.sheetName();
        List<ExcelColumnDefinition> columns = FesodStreamWriter.resolveColumns(clazz);
        IteratorSupplier supplier = () -> data.stream()
                .map(row -> toRowMap(row, columns)).iterator();
        return export(supplier, columns, StrUtil.blankToDefault(sheetName, clazz.getSimpleName()));
    }
    /**
     * 裸写入门面（编程式——动态列场景：newWriter → writeRow → finish）。
     *
     * @param columnNames 列名（单级表头）
     * @param outputStream 输出流（调用方管理生命周期）
     * @return 流式 writer
     */
    public FesodStreamWriter newWriter(List<String> columnNames, java.io.OutputStream outputStream) {
        List<ExcelColumnDefinition> columns = new ArrayList<>();
        for (int i = 0; i < columnNames.size(); i++) {
            String name = columnNames.get(i);
            columns.add(new ExcelColumnDefinition(name, name, ExcelColumnDefinition.TYPE_TEXT,
                    20, i, null, null, null, null, null));
        }
        return new FesodStreamWriter(outputStream, "Sheet1", columns, formatter);
    }

    /**
     * 导出产物上传 file 中心（异步任务链——临时文件形态规避双内存[评审 P2-3]）。
     *
     * @param bytes      导出内容
     * @param fileName   文件名（含扩展名）
     * @return 文件元数据（fileId 锚）
     */
    public String uploadExportArtifact(byte[] bytes, String fileName) {
        return fileChannel.publishArtifact(new ByteArrayInputStream(bytes), fileName,
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    }

    // ==================== 导入（Q5 九步编排 + Q8 校验 + Q5-Ext 分批） ====================

    /**
     * 导入（无规则形态——字典/格式两层仍生效，其余三层跳过）。
     *
     * @param inputStream Excel 流（file 中心下载所得或直传）
     * @param columns     期望列（表头校验依据）
     * @param handler     导入处理器
     * @param params      业务参数（透传 handler）
     * @return 导入结果
     */
    public ImportResult importData(InputStream inputStream, List<ExcelColumnDefinition> columns,
                                   ExcelImportHandler handler, Map<String, Object> params) {
        return importData(inputStream, columns, List.of(), handler, params);
    }

    /**
     * 导入（流式逐行→校验→批量 handler→错误收集——同步形态）。
     *
     * <p><b>校验编排</b>（Q8）：表头两层在流读前置；行级五层经校验内核——
     * 失败行进错误清单跳过 handler（handler 只见有效行）。
     * <b>分批分流</b>（Q5-Ext）：batch-import-enabled 开启时超限不拒——
     * 流式顺序处理+段进度锚（每 maxImportRows 行一锚，批 6 任务链复用此边界做进度/取消）。</p>
     *
     * @param inputStream Excel 流（file 中心下载所得或直传）
     * @param columns     期望列（表头校验依据）
     * @param rules       导入规则（必填/正则/长度——空集只走列定义层）
     * @param handler     导入处理器
     * @param params      业务参数（透传 handler）
     * @return 导入结果（成功/失败/错误清单——错误报告的生成由调用方决定是否触发）
     */
    public ImportResult importData(InputStream inputStream, List<ExcelColumnDefinition> columns,
                                   List<ExcelImportRule> rules, ExcelImportHandler handler,
                                   Map<String, Object> params) {
        return importData(inputStream, columns, rules, handler, params, null);
    }

    /**
     * 导入（流式逐行→校验→批量 handler→错误收集——同步/异步同构）。
     *
     * <p><b>校验编排</b>（Q8）：表头两层在流读前置；行级五层经校验内核——
     * 失败行进错误清单跳过 handler（handler 只见有效行）。
     * <b>分批分流</b>（Q5-Ext）：batch-import-enabled 开启时超限不拒——
     * 流式顺序处理+段进度锚。<b>任务链回调</b>（Q4）：批边界查取消
     * （200 行一批的天然检查点——记录 7），段边界上报进度（任务执行器注入
     * listener；同步链路 null 即无回调）。</p>
     *
     * @param inputStream Excel 流（file 中心下载所得或直传）
     * @param columns     期望列（表头校验依据）
     * @param rules       导入规则（必填/正则/长度——空集只走列定义层）
     * @param handler     导入处理器
     * @param params      业务参数（透传 handler）
     * @param progress    进度监听（可空——异步任务链注入；同步链路无回调）
     * @return 导入结果（成功/失败/错误清单——错误报告的生成由调用方决定是否触发）
     */
    public ImportResult importData(InputStream inputStream, List<ExcelColumnDefinition> columns,
                                   List<ExcelImportRule> rules, ExcelImportHandler handler,
                                   Map<String, Object> params,
                                   @Nullable ExcelTaskProgressListener progress) {
        Long tenantId = currentTenant();
        Long userId = UserContext.getUserId();
        ExcelImportContext context = new ExcelImportContext(tenantId, userId, null, params);
        ImportSummary summary = new ImportSummary();
        int batchSize = Math.max(properties.getBatchImportSize(), 1);
        // Q5-Ext 分批分流：开分批导入则不限行数（超限自动顺序处理——手动拆分的框架化）
        int maxRows = properties.isBatchImportEnabled() ? 0 : properties.getMaxImportRows();
        long segmentSize = Math.max(properties.getMaxImportRows(), 1);
        List<ExcelImportRow> batch = new ArrayList<>(batchSize);
        List<ExcelImportRule> safeRules = ObjectUtil.defaultIfNull(rules, List.of());
        ExcelTaskProgressListener safeProgress =
                ObjectUtil.defaultIfNull(progress, ExcelTaskProgressListener.NOOP);
        // 流式逐行（行号全局——错误报告修剪重传锚）
        FesodStreamReader.read(inputStream, columns, "ignore", maxRows,
                (rowIndex, row) -> {
                    summary.total++;
                    // 行级校验（Q8 五层——失败行进错误清单跳过 handler）
                    List<ExcelRowError> rowErrors =
                            validationKernel.validateRow(rowIndex, row, columns, safeRules);
                    if (!rowErrors.isEmpty()) {
                        summary.failed++;
                        summary.errors.addAll(rowErrors);
                        return;
                    }
                    batch.add(new ExcelImportRow(rowIndex, row));
                    if (batch.size() >= batchSize) {
                        flushBatch(context, handler, batch, summary);
                        // 批边界进度上报（批 200 一报——任务行计数与心跳；段边界仅运维日志锚）
                        safeProgress.onSegment(summary.total, summary.success, summary.failed);
                        // 批边界取消检查（Q4——200 行批的天然检查点，记录 7 同边界）
                        if (safeProgress.isCanceled()) {
                            throw new ExcelTaskCanceledException();
                        }
                    }
                    // 段进度锚（Q5-Ext 批间检查点——运维日志锚）
                    if (summary.total % segmentSize == 0) {
                        log.info("[scorpio][excel] 导入检查点：已处理 {} 行（成功 {} / 失败 {}）",
                                summary.total, summary.success, summary.failed);
                    }
                });
        if (!batch.isEmpty()) {
            flushBatch(context, handler, batch, summary);
            // 尾批进度上报（评审 P0-1 连带发现：不足批阈值的最后一批 flush 后
            // 无 onSegment 回调——任务行计数停在最后一个完整批边界，最后一行
            // 永远不上报；taskListener 差值法下此处增量=尾批行数）
            safeProgress.onSegment(summary.total, summary.success, summary.failed);
        }
        return new ImportResult(summary.total, summary.success, summary.failed, summary.errors);
    }

    // ==================== 模板（Q8 六件） ====================

    /**
     * 格式化器访问（任务执行器导出链复用——列定义直给场景与门面同源格式化）。
     *
     * @return 格式化器
     */
    public ExcelCellFormatter formatter() {
        return formatter;
    }

    /**
     * 生成导入模板（必填标记(*)/示例值/字段说明/字典下拉/格式提示/图片列说明——
     * 列定义+规则合成，模板即导入规范文档）。
     *
     * @param columns   列定义集
     * @param rules     导入规则（模板三件的来源）
     * @param sheetName sheet 名
     * @return 模板字节（xlsx——同步直返不落存，与同步导出同款裁决）
     */
    public byte[] generateTemplate(List<ExcelColumnDefinition> columns, List<ExcelImportRule> rules,
                                   String sheetName) {
        return templateGenerator.generate(columns, rules, sheetName);
    }

    /**
     * 错误报告生成（上传 file 中心——行号/字段名/原因三件）。
     *
     * @param errors 错误清单
     * @param templateName 源文件名（报告命名锚）
     * @return 文件元数据
     */
    public String uploadErrorReport(List<ExcelRowError> errors,
                                   String templateName) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (FesodStreamWriter writer = new FesodStreamWriter(out, "导入错误报告",
                List.of(column("行号", 10), column("字段", 20), column("原因", 60)), formatter)) {
            for (ExcelRowError error : errors) {
                writer.writeRow(Map.of("行号", String.valueOf(error.rowIndex()),
                        "字段", StrUtil.nullToEmpty(error.fieldName()),
                        "原因", StrUtil.nullToEmpty(error.message())));
            }
            writer.finish();
        }
        return fileChannel.publishArtifact(new ByteArrayInputStream(out.toByteArray()),
                "错误报告-" + StrUtil.nullToEmpty(templateName) + ".xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    }

    // ==================== 内部 ====================

    private void flushBatch(ExcelImportContext context, ExcelImportHandler handler,
                            List<ExcelImportRow> batch, ImportSummary summary) {
        try {
            List<ExcelRowError> errors = handler.handle(context, List.copyOf(batch));
            if (ObjectUtil.isNull(errors) || errors.isEmpty()) {
                summary.success += batch.size();
            } else {
                // 部分行失败：错误行计失败，其余计成功（单行失败不阻断）
                summary.failed += errors.size();
                summary.success += batch.size() - errors.size();
                summary.errors.addAll(errors);
            }
        } catch (Exception e) {
            // handler 整批异常：整批计失败（错误原因记批级首行）
            summary.failed += batch.size();
            summary.errors.add(new ExcelRowError(
                    batch.getFirst().rowIndex(), null, "批次处理异常: " + e.getClass().getSimpleName()));
            log.error("[scorpio][excel] 导入批次异常（行 {} 起 {} 行）: {}",
                    batch.getFirst().rowIndex(), batch.size(), e.getMessage(), e);
        }
        batch.clear();
    }

    private void checkSyncRowLimit(List<ExcelColumnDefinition> columns) {
        // 列模型校验（空列模型无意义）
        if (ObjectUtil.isEmpty(columns)) {
            throw new FrameworkException(ExcelReason.EXCEL_CONFIG_NOT_FOUND);
        }
    }

    private Map<String, Object> toRowMap(Object row, List<ExcelColumnDefinition> columns) {
        Map<String, Object> map = new HashMap<>();
        for (ExcelColumnDefinition column : columns) {
            try {
                java.lang.reflect.Field field = row.getClass().getDeclaredField(column.fieldName());
                field.setAccessible(true);
                map.put(column.fieldName(), field.get(row));
            } catch (ReflectiveOperationException e) {
                map.put(column.fieldName(), null);
            }
        }
        return map;
    }

    private Long currentTenant() {
        Long tenantId = TenantContext.getTenantId();
        return ObjectUtil.isNull(tenantId) ? 1L : tenantId;
    }

    private ExcelColumnDefinition column(String name, int width) {
        return new ExcelColumnDefinition(name, name, ExcelColumnDefinition.TYPE_TEXT,
                width, 0, null, null, null, null, null);
    }

    /**
     * 迭代器供应（导出主入口的流式数据源）。
     */
    @FunctionalInterface
    public interface IteratorSupplier {
        Iterator<Map<String, Object>> get();
    }

    /**
     * 导入汇总（内部计数）。
     */
    private static class ImportSummary {
        long total;
        long success;
        long failed;
        final List<ExcelRowError> errors = new ArrayList<>();
    }

    /**
     * 导入结果（total/success/failed/errors 四件——错误报告由调用方决定生成）。
     */
    public record ImportResult(long total, long success, long failed,
                              List<ExcelRowError> errors) {
    }
}
