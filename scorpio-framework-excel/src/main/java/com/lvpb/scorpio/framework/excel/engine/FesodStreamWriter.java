package com.lvpb.scorpio.framework.excel.engine;

import com.lvpb.scorpio.framework.excel.annotation.ExcelColumn;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.write.builder.ExcelWriterBuilder;
import org.apache.fesod.sheet.write.metadata.WriteSheet;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Fesod 流式写引擎（32 号 Q2/Q3——注解式/编程式/注册式三形态共用的写出内核）。
 *
 * <p><b>流式纪律</b>：行经内部缓冲（buffer 字段）批量刷（默认 500 行/批）——
 * 大数据导出内存恒定批次级；每格过 {@link ExcelFormulaGuard} 公式防护+
 * {@link ExcelCellFormatter} 格式化（脱敏/翻译/日期）。</p>
 *
 * <p><b>三形态路由</b>（Q3）：注解式（VO class+@ExcelColumn 反射列模型）/
 * 编程式（列定义 List 直给——裸写入门面的底层）/注册式（ExcelDataSource 的
 * definition 列模型）——全部汇入本类的 HeadBuilder+Map 行写出。</p>
 *
 * @author lvpb
 */
public class FesodStreamWriter implements AutoCloseable {

    /**
     * 行缓冲刷盘阈值（内存恒定批次级）
     */
    private static final int FLUSH_THRESHOLD = 500;

    private final ExcelWriter writer;
    private final WriteSheet sheet;
    private final ExcelCellFormatter formatter;
    private final List<ExcelColumnDefinition> columns;
    private final List<Map<String, Object>> buffer = new ArrayList<>();
    private long written;

    /**
     * 构造（列模型直给——编程式/注册式形态）。
     *
     * @param outputStream 输出流
     * @param sheetName    sheet 名
     * @param columns      列定义（序即列序）
     * @param formatter    格式化器（脱敏/翻译/日期）
     */
    public FesodStreamWriter(OutputStream outputStream, String sheetName,
                             List<ExcelColumnDefinition> columns, ExcelCellFormatter formatter) {
        this.columns = columns;
        this.formatter = formatter;
        ExcelWriterBuilder builder = FesodSheet.write(outputStream);
        // 列模型经 HeadBuilder 无 Bean 流式表头（Fesod 2.1 官方能力——编程式核心）
        builder.head(headBuilder -> {
            for (ExcelColumnDefinition column : columns) {
                headBuilder.column(column.columnName());
            }
        });
        this.writer = builder.build();
        this.sheet = FesodSheet.writerSheet(StrUtil.blankToDefault(sheetName, "Sheet1")).build();
    }

    /**
     * 写一行（key=字段名 value=原值——格式化+防护由本类内聚）。
     *
     * @param row 行数据
     */
    public void writeRow(Map<String, Object> row) {
        buffer.add(row);
        if (buffer.size() >= FLUSH_THRESHOLD) {
            flush();
        }
    }

    /**
     * 已写出行数（进度锚）。
     *
     * @return 行数
     */
    public long written() {
        return written;
    }

    /**
     * 完成（刷残余+关 writer——调用方负责关流）。
     */
    public void finish() {
        flush();
        writer.finish();
    }

    @Override
    public void close() {
        // AutoCloseable 兜底（异常路径的 writer 释放；正常路径调 finish）
        try {
            writer.finish();
        } catch (Exception e) {
            // 已 finish 的二次调用忽略
        }
    }

    /**
     * 刷缓冲（格式化+防护+写出——行数据 Map→按列序的 Object[]）。
     */
    private void flush() {
        if (buffer.isEmpty()) {
            return;
        }
        // List 行（Fesod 2.1 对 Object[] 行走 cglib Bean 路径炸 array class——List 稳定）
        List<List<Object>> rows = new ArrayList<>(buffer.size());
        for (Map<String, Object> row : buffer) {
            List<Object> cells = new ArrayList<>(columns.size());
            for (int i = 0; i < columns.size(); i++) {
                ExcelColumnDefinition column = columns.get(i);
                Object formatted = formatter.format(column, row.get(column.fieldName()));
                cells.add(ExcelFormulaGuard.guard(formatted));
            }
            rows.add(cells);
        }
        writer.write(rows, sheet);
        written += buffer.size();
        buffer.clear();
    }

    /**
     * 注解式列模型解析（VO class 的 @ExcelExport/@ExcelColumn 反射——静态形态）。
     *
     * @param clazz VO 类
     * @return 列定义集（按 order 升序）
     */
    public static List<ExcelColumnDefinition> resolveColumns(Class<?> clazz) {
        List<ExcelColumnDefinition> columns = new ArrayList<>();
        for (java.lang.reflect.Field field : clazz.getDeclaredFields()) {
            ExcelColumn annotation =
                    field.getAnnotation(ExcelColumn.class);
            if (ObjectUtil.isNull(annotation) || !annotation.export()) {
                continue;
            }
            String columnName = StrUtil.blankToDefault(annotation.value(), field.getName());
            String columnType = resolveType(field.getType());
            columns.add(new ExcelColumnDefinition(field.getName(), columnName, columnType,
                    annotation.width(), annotation.order(), annotation.dateFormat(),
                    toNull(annotation.numberFormat()), toNull(annotation.dictType()),
                    toNull(annotation.maskType()), toNull(annotation.permissionCode())));
        }
        columns.sort(java.util.Comparator.comparingInt(ExcelColumnDefinition::orderNum));
        if (columns.isEmpty()) {
            throw new FrameworkException(ExcelReason.EXCEL_CONFIG_NOT_FOUND);
        }
        return columns;
    }

    /**
     * 字段类型→列类型（简单映射——复杂类型按 TEXT 兜底）。
     */
    private static String toNull(String value) {
        return StrUtil.isBlank(value) ? null : value;
    }

    private static String resolveType(Class<?> type) {
        if (Number.class.isAssignableFrom(type) || type.isPrimitive()) {
            return ExcelColumnDefinition.TYPE_NUMBER;
        }
        if (java.time.temporal.Temporal.class.isAssignableFrom(type)) {
            return ExcelColumnDefinition.TYPE_DATE;
        }
        if (Boolean.class == type || boolean.class == type) {
            return ExcelColumnDefinition.TYPE_BOOLEAN;
        }
        return ExcelColumnDefinition.TYPE_TEXT;
    }
}
