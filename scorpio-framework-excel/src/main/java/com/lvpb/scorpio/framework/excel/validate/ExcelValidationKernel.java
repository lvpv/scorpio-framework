package com.lvpb.scorpio.framework.excel.validate;

import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.spi.ExcelRowError;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.PatternSyntaxException;

/**
 * 导入行校验。字典列在 {@link ExcelDictProvider} 在场时接受标签或存储值，并把单元格改写成存储值。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class ExcelValidationKernel {

    private static final String DEFAULT_DATE_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private final @Nullable ExcelDictProvider dictProvider;

    /**
     * @param dictProvider 字典；可空时跳过字典层
     */
    public ExcelValidationKernel(@Nullable ExcelDictProvider dictProvider) {
        this.dictProvider = dictProvider;
    }

    /**
     * 校验一行。通过的字典列会就地改成存储值。
     *
     * @param rowIndex 全局行号
     * @param row      行数据（键为字段名，可被改写）
     * @param columns  列
     * @param rules    规则；空则只走列定义层
     * @return 错误；空表示有效行
     */
    public List<ExcelRowError> validateRow(int rowIndex, Map<String, Object> row,
                                            List<ExcelColumnDefinition> columns,
                                            List<ExcelImportRule> rules) {
        List<ExcelRowError> errors = new ArrayList<>();
        Map<String, ExcelImportRule> ruleMap = new HashMap<>();
        for (ExcelImportRule rule : rules) {
            ruleMap.putIfAbsent(rule.fieldName(), rule);
        }
        for (ExcelColumnDefinition column : columns) {
            Object value = row.get(column.fieldName());
            String text = cellText(value);
            ExcelImportRule rule = ruleMap.get(column.fieldName());
            if (Objects.nonNull(rule) && rule.required() && (!StringUtils.hasText(text))) {
                errors.add(new ExcelRowError(rowIndex, column.fieldName(), "必填项为空"));
                continue;
            }
            if ((!StringUtils.hasText(text))) {
                continue;
            }
            if (Objects.nonNull(rule) && (StringUtils.hasText(rule.regex()))) {
                try {
                    if (!text.matches(rule.regex())) {
                        errors.add(new ExcelRowError(rowIndex, column.fieldName(), "格式不符"));
                    }
                } catch (PatternSyntaxException ex) {
                    log.warn("[scorpio][excel] 列 {} 的正则非法（{}），跳过该层", column.fieldName(), rule.regex());
                }
            }
            if ((StringUtils.hasText(column.dictType())) && Objects.nonNull(dictProvider)) {
                String stored = storedDictValue(column.dictType(), text);
                if (Objects.isNull(stored)) {
                    errors.add(new ExcelRowError(rowIndex, column.fieldName(), "值不在字典范围内"));
                } else {
                    row.put(column.fieldName(), stored);
                }
            }
            String formatError = validateFormat(column, value);
            if ((StringUtils.hasText(formatError))) {
                errors.add(new ExcelRowError(rowIndex, column.fieldName(), formatError));
            }
            if (Objects.nonNull(rule) && rule.hasLengthConstraint()) {
                int length = text.length();
                boolean tooShort = rule.minLength() > 0 && length < rule.minLength();
                boolean tooLong = rule.maxLength() > 0 && length > rule.maxLength();
                if (tooShort || tooLong) {
                    errors.add(new ExcelRowError(rowIndex, column.fieldName(),
                            "长度不符（要求 " + rangeText(rule) + "，实际 " + length + "）"));
                }
            }
        }
        return errors;
    }

    /**
     * 标签命中则返回存储值；已经是存储值则原样返回；字典为空时保持原文；都不是则返回 null。
     */
    private @Nullable String storedDictValue(String dictType, String text) {
        if (Objects.isNull(dictProvider)) {
            return text;
        }
        Map<String, String> labels = dictProvider.labelValueMap(dictType);
        if (labels.isEmpty()) {
            return text;
        }
        if (labels.containsKey(text)) {
            return labels.get(text);
        }
        if (labels.containsValue(text)) {
            return text;
        }
        return null;
    }

    private String validateFormat(ExcelColumnDefinition column, Object value) {
        if (ExcelColumnDefinition.TYPE_DATE.equals(column.columnType())) {
            if (value instanceof LocalDateTime) {
                return null;
            }
            String pattern = (!StringUtils.hasText(column.dateFormat()) ? DEFAULT_DATE_PATTERN : column.dateFormat());
            try {
                LocalDateTime.parse(String.valueOf(value), DateTimeFormatter.ofPattern(pattern));
                return null;
            } catch (DateTimeParseException ex) {
                return "日期格式不符（期望 " + pattern + "）";
            }
        }
        if (ExcelColumnDefinition.TYPE_NUMBER.equals(column.columnType())) {
            if (value instanceof Number) {
                return null;
            }
            if (isParsableNumber(String.valueOf(value))) {
                return null;
            }
            return "应为数字";
        }
        return null;
    }

    private static @Nullable String cellText(@Nullable Object value) {
        if (Objects.isNull(value)) {
            return null;
        }
        if (value instanceof Number number) {
            try {
                BigDecimal decimal = value instanceof BigDecimal big ? big : new BigDecimal(number.toString());
                String plain = decimal.stripTrailingZeros().toPlainString();
                return plain.isEmpty() ? null : plain;
            } catch (NumberFormatException ex) {
                return number.toString();
            }
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private String rangeText(ExcelImportRule rule) {
        String lower = rule.minLength() > 0 ? String.valueOf(rule.minLength()) : "0";
        String upper = rule.maxLength() > 0 ? String.valueOf(rule.maxLength()) : "不限";
        return lower + " ~ " + upper + " 字符";
    }

    private static boolean isParsableNumber(String text) {
        if (!StringUtils.hasText(text)) {
            return false;
        }
        try {
            new java.math.BigDecimal(text.trim());
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }
}
