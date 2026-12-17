package com.lvpb.scorpio.framework.excel.engine;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.annotation.ExcelColumn;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.write.builder.ExcelWriterBuilder;
import org.apache.fesod.sheet.write.metadata.WriteSheet;
import org.springframework.util.StringUtils;

import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Fesod 流式写。{@link #written()} 按已接收行计数，不等到刷盘批次。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class FesodStreamWriter implements AutoCloseable {

    private static final int FLUSH_THRESHOLD = 500;

    private final ExcelWriter writer;
    private final WriteSheet sheet;
    private final ExcelCellFormatter formatter;
    private final List<ExcelColumnDefinition> columns;
    private final List<Map<String, Object>> buffer = new ArrayList<>();
    private long accepted;
    private boolean sheetOpened;

    /**
     * @param outputStream 输出流（调用方关闭）
     * @param sheetName    sheet 名
     * @param columns      列（顺序即表头顺序）
     * @param formatter    格式化器
     */
    public FesodStreamWriter(OutputStream outputStream, String sheetName,
                             List<ExcelColumnDefinition> columns, ExcelCellFormatter formatter) {
        if ((Objects.isNull(columns) || columns.isEmpty())) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMNS_REQUIRED);
        }
        this.columns = List.copyOf(columns);
        this.formatter = formatter;
        ExcelWriterBuilder builder = FesodSheet.write(outputStream);
        builder.head(headBuilder -> {
            for (ExcelColumnDefinition column : this.columns) {
                headBuilder.column(column.columnName());
            }
        });
        this.writer = builder.build();
        this.sheet = FesodSheet.writerSheet((!StringUtils.hasText(sheetName) ? "Sheet1" : sheetName)).build();
    }

    /**
     * 接收一行。计数立即增加，满批再刷盘。
     *
     * @param row 键为字段名
     */
    public void writeRow(Map<String, Object> row) {
        accepted++;
        buffer.add(row);
        if (buffer.size() >= FLUSH_THRESHOLD) {
            flush();
        }
    }

    /**
     * 已接收行数（含尚未刷盘的行）。
     *
     * @return 行数
     */
    public long written() {
        return accepted;
    }

    /**
     * 刷残余并结束 writer。
     */
    public void finish() {
        openSheet();
        flush();
        writer.finish();
    }

    /**
     * 关闭并释放占用的资源。
     */
    @Override
    public void close() {
        try {
            writer.finish();
        } catch (RuntimeException ex) {
            // 已 finish 的二次调用忽略
        }
    }

    private void openSheet() {
        if (sheetOpened) {
            return;
        }
        writer.write(List.of(), sheet);
        sheetOpened = true;
    }

    private void flush() {
        if (buffer.isEmpty()) {
            return;
        }
        openSheet();
        List<List<Object>> rows = new ArrayList<>(buffer.size());
        for (Map<String, Object> row : buffer) {
            List<Object> cells = new ArrayList<>(columns.size());
            for (ExcelColumnDefinition column : columns) {
                Object formatted = formatter.format(column, row.get(column.fieldName()));
                cells.add(ExcelFormulaGuard.guard(formatted));
            }
            rows.add(cells);
        }
        writer.write(rows, sheet);
        buffer.clear();
    }

    /**
     * 从注解解析列，包含父类字段。Long / BigInteger 或 {@link ExcelColumn#longText()} 按长整型文本列。
     *
     * @param clazz 行类型
     * @return 按 order 升序的列
     */
    public static List<ExcelColumnDefinition> resolveColumns(Class<?> clazz) {
        List<ExcelColumnDefinition> columns = new ArrayList<>();
        Class<?> current = clazz;
        while (Objects.nonNull(current) && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                    continue;
                }
                ExcelColumn annotation = field.getAnnotation(ExcelColumn.class);
                if (Objects.isNull(annotation) || !annotation.export()) {
                    continue;
                }
                boolean longText = annotation.longText()
                        || field.getType() == Long.class
                        || field.getType() == long.class
                        || field.getType() == BigInteger.class;
                String columnType = longText ? ExcelColumnDefinition.TYPE_TEXT : resolveType(field.getType());
                if (!longText && (StringUtils.hasText(annotation.dictType()))) {
                    columnType = ExcelColumnDefinition.TYPE_DICT;
                }
                String columnName = (!StringUtils.hasText(annotation.value()) ? field.getName() : annotation.value());
                columns.add(new ExcelColumnDefinition(field.getName(), columnName, columnType,
                        annotation.width(), annotation.order(), annotation.dateFormat(),
                        blankToNull(annotation.numberFormat()), blankToNull(annotation.dictType()),
                        blankToNull(annotation.maskType()), longText));
            }
            current = current.getSuperclass();
        }
        columns.sort(Comparator.comparingInt(ExcelColumnDefinition::orderNum));
        if (columns.isEmpty()) {
            throw new FrameworkException(ExcelReason.EXCEL_COLUMNS_REQUIRED);
        }
        return columns;
    }

    private static String blankToNull(String value) {
        return (!StringUtils.hasText(value)) ? null : value;
    }

    private static String resolveType(Class<?> type) {
        if (Number.class.isAssignableFrom(type) || (type.isPrimitive() && type != boolean.class && type != char.class)) {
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
