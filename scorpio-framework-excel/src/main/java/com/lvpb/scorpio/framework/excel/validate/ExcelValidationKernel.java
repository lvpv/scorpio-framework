package com.lvpb.scorpio.framework.excel.validate;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.excel.spi.ExcelColumnDefinition;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.spi.ExcelRowError;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.PatternSyntaxException;

/**
 * 导入校验内核（32 号 Q8 七层的 3~7 层——1/2 层表头校验在 FesodStreamReader 前置）。
 *
 * <p><b>层次与依据</b>：必填/正则/长度三层依据 {@link ExcelImportRule}
 * （无规则自动跳过）；字典/日期数字格式两层依据列定义（columnType/dictType——
 * 与规则无关恒生效，字典层在 DictProvider 缺席时降级跳过）。校验失败行
 * 返回行级错误由编排方拦截（不进 handler——ExcelImportHandler 只见有效行）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class ExcelValidationKernel {

    /**
     * 日期格式缺省（与 @ExcelColumn.dateFormat 缺省一致）
     */
    private static final String DEFAULT_DATE_PATTERN = "yyyy-MM-dd HH:mm:ss";

    private final @Nullable ExcelDictProvider dictProvider;

    /**
     * 构造注入。
     *
     * @param dictProvider 字典提供者（可空——无注册降级跳过字典层）
     */
    public ExcelValidationKernel(@Nullable ExcelDictProvider dictProvider) {
        this.dictProvider = dictProvider;
    }

    /**
     * 行级校验（层 3 必填/层 4 正则/层 5 字典/层 6 格式/层 7 长度）。
     *
     * @param rowIndex 全局行号（错误报告锚——记录 8 全局语义）
     * @param row      行数据（key=字段名）
     * @param columns  列定义集（字典/格式层的依据）
     * @param rules    规则集（必填/正则/长度层的依据——空集只走列定义层）
     * @return 行级错误清单（空=有效行）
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
            String text = ObjectUtil.isNull(value) ? null : String.valueOf(value);
            ExcelImportRule rule = ruleMap.get(column.fieldName());
            // 层 3 必填
            if (ObjectUtil.isNotNull(rule) && rule.required() && StrUtil.isBlank(text)) {
                errors.add(new ExcelRowError(rowIndex, column.fieldName(), "必填项为空"));
                continue;
            }
            if (StrUtil.isBlank(text)) {
                continue;
            }
            // 层 4 正则（规则本身非法降级跳过——不炸导入）
            if (ObjectUtil.isNotNull(rule) && StrUtil.isNotBlank(rule.regex())) {
                try {
                    if (!text.matches(rule.regex())) {
                        errors.add(new ExcelRowError(rowIndex, column.fieldName(), "格式不符"));
                    }
                } catch (PatternSyntaxException e) {
                    log.warn("[scorpio][excel] 列 {} 的正则规则非法（{}）——跳过该层校验",
                            column.fieldName(), rule.regex());
                }
            }
            // 层 5 字典标签/值
            if (StrUtil.isNotBlank(column.dictType()) && ObjectUtil.isNotNull(dictProvider)) {
                Map<String, String> labelMap = dictProvider.labelValueMap(column.dictType());
                if (!labelMap.isEmpty() && !labelMap.containsKey(text)) {
                    errors.add(new ExcelRowError(rowIndex, column.fieldName(), "值不在字典范围内"));
                }
            }
            // 层 6 日期/数字格式
            String formatError = validateFormat(column, value);
            if (StrUtil.isNotBlank(formatError)) {
                errors.add(new ExcelRowError(rowIndex, column.fieldName(), formatError));
            }
            // 层 7 长度范围
            if (ObjectUtil.isNotNull(rule) && rule.hasLengthConstraint()) {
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
     * 格式层（DATE 列按 dateFormat 可解析；NUMBER 列为数字——Fesod 已解析的原生类型直过）。
     */
    private String validateFormat(ExcelColumnDefinition column, Object value) {
        if (ExcelColumnDefinition.TYPE_DATE.equals(column.columnType())) {
            if (value instanceof LocalDateTime) {
                return null;
            }
            String pattern = StrUtil.blankToDefault(column.dateFormat(), DEFAULT_DATE_PATTERN);
            try {
                LocalDateTime.parse(String.valueOf(value), DateTimeFormatter.ofPattern(pattern));
                return null;
            } catch (DateTimeParseException e) {
                return "日期格式不符（期望 " + pattern + "）";
            }
        }
        if (ExcelColumnDefinition.TYPE_NUMBER.equals(column.columnType())) {
            if (value instanceof Number) {
                return null;
            }
            if (NumberUtil.isNumber(String.valueOf(value))) {
                return null;
            }
            return "应为数字";
        }
        return null;
    }

    /**
     * 长度范围描述（错误信息可读段）。
     */
    private String rangeText(ExcelImportRule rule) {
        String lower = rule.minLength() > 0 ? String.valueOf(rule.minLength()) : "0";
        String upper = rule.maxLength() > 0 ? String.valueOf(rule.maxLength()) : "不限";
        return lower + " ~ " + upper + " 字符";
    }
}
