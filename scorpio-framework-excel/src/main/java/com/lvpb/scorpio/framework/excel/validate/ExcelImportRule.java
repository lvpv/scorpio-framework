package com.lvpb.scorpio.framework.excel.validate;

import lombok.Builder;
import org.jspecify.annotations.Nullable;

/**
 * 导入规则（32 号 Q8——列级校验规则与模板属性的统一载体）。
 *
 * <p><b>同源设计</b>：校验层（必填/正则/长度——字典与格式层依据列定义）与
 * 模板件（必填标记(*)/示例值/字段说明）共享本模型——模板下载即导入规范文档
 * （Q8 裁决原话）。唯一性归业务 handler（39 号 5.3 边界——框架不越权）。</p>
 *
 * @param fieldName   关联列的字段名（与 ExcelColumnDefinition.fieldName 对齐）
 * @param required    必填（层 3——空值报"必填项为空"）
 * @param regex       正则（层 4——值不匹配报"格式不符"）
 * @param minLength   最小长度（层 7——0 为不限）
 * @param maxLength   最大长度（层 7——0 为不限）
 * @param example     示例值（模板行 2——导入规范的活样例）
 * @param description 字段说明（模板行 3——业务语义说明）
 * @author lvpb
 */
@Builder
public record ExcelImportRule(
        String fieldName,
        boolean required,
        @Nullable String regex,
        int minLength,
        int maxLength,
        @Nullable String example,
        @Nullable String description) {

    /**
     * 便捷构造（仅字段名——无约束）。
     *
     * @param fieldName 字段名
     * @return 规则
     */
    public static ExcelImportRule of(String fieldName) {
        return ExcelImportRule.builder().fieldName(fieldName).build();
    }

    /**
     * 是否有长度约束（任一边界有效即有）。
     *
     * @return true 有约束
     */
    public boolean hasLengthConstraint() {
        return minLength > 0 || maxLength > 0;
    }
}
