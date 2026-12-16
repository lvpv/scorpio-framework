package com.lvpb.scorpio.framework.excel.engine;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.spi.ExcelMasker;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 单元格格式化：脱敏、字典标签、日期、长整型文本。
 *
 * <p>列上有 {@code maskType} 时必须拿到 {@link ExcelMasker} 并成功脱敏，否则失败，不回落明文。</p>
 *
 * @author lvpb
 */
public class ExcelCellFormatter {

    private final @Nullable ExcelMasker masker;
    private final @Nullable ExcelDictProvider dictProvider;

    /**
     * @param masker       脱敏桥；可空，但遇到 maskType 会失败
     * @param dictProvider 字典；可空时字典列保持原值
     */
    public ExcelCellFormatter(@Nullable ExcelMasker masker, @Nullable ExcelDictProvider dictProvider) {
        this.masker = masker;
        this.dictProvider = dictProvider;
    }

    /**
     * 格式化一个单元格。
     *
     * @param column 列
     * @param value  原值
     * @return 写出值
     */
    public @Nullable Object format(ExcelColumnDefinition column, @Nullable Object value) {
        if (value == null) {
            return null;
        }
        if ((column.maskType() != null && !column.maskType().isBlank())) {
            if (masker == null) {
                throw new FrameworkException(ExcelReason.EXCEL_MASK_REQUIRED,
                        "列 " + column.columnName() + " 配置了 maskType=" + column.maskType()
                                + "，但脱敏服务未装配，拒绝明文导出");
            }
            String raw = value instanceof String text ? text : String.valueOf(value);
            value = masker.mask(column.maskType(), raw);
            if (value == null) {
                return null;
            }
        }
        if (ExcelColumnDefinition.TYPE_DICT.equals(column.columnType())
                && (column.dictType() != null && !column.dictType().isBlank()) && dictProvider != null) {
            String label = dictProvider.toLabel(column.dictType(), String.valueOf(value));
            value = label == null ? value : label;
        }
        if (value instanceof LocalDateTime dateTime) {
            String pattern = (column.dateFormat() == null || column.dateFormat().isBlank() ? "yyyy-MM-dd HH:mm:ss" : column.dateFormat());
            return dateTime.format(DateTimeFormatter.ofPattern(pattern));
        }
        if (column.longText() || ExcelLongText.exceedsSafeInteger(value)) {
            return ExcelLongText.toPlain(value);
        }
        return value;
    }
}
