package com.lvpb.scorpio.framework.excel.engine;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.spi.ExcelMasker;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * 单元格格式化：脱敏、字典标签、日期、长整型文本。
 *
 * <p>列上有 {@code maskType} 时必须拿到 {@link ExcelMasker} 并成功脱敏，否则失败，不回落明文。</p>
 *
 * @author lvpb
 * @since 2026-12-02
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
        if (Objects.isNull(value)) {
            return null;
        }
        if ((StringUtils.hasText(column.maskType()))) {
            if (Objects.isNull(masker)) {
                throw new FrameworkException(ExcelReason.EXCEL_MASK_REQUIRED,
                        "列 " + column.columnName() + " 配置了 maskType=" + column.maskType()
                                + "，但脱敏服务未装配，拒绝明文导出");
            }
            String raw = value instanceof String text ? text : String.valueOf(value);
            value = masker.mask(column.maskType(), raw);
            if (Objects.isNull(value)) {
                return null;
            }
        }
        if (ExcelColumnDefinition.TYPE_DICT.equals(column.columnType())
                && (StringUtils.hasText(column.dictType())) && Objects.nonNull(dictProvider)) {
            String label = dictProvider.toLabel(column.dictType(), String.valueOf(value));
            value = Objects.isNull(label) ? value : label;
        }
        if (value instanceof LocalDateTime dateTime) {
            String pattern = (!StringUtils.hasText(column.dateFormat()) ? "yyyy-MM-dd HH:mm:ss" : column.dateFormat());
            return dateTime.format(DateTimeFormatter.ofPattern(pattern));
        }
        if (column.longText() || ExcelLongText.exceedsSafeInteger(value)) {
            return ExcelLongText.toPlain(value);
        }
        return value;
    }
}
