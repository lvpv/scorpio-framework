package com.lvpb.scorpio.framework.expression.execute;

import org.jspecify.annotations.Nullable;

/**
 * 字段级错误（35 号 Q6——per-field 结构化，永不静默 null）。
 *
 * @param fieldCode       出错字段
 * @param errorType       错误类型（五枚举）
 * @param message         用户可读消息（异常摘要——不含敏感值）
 * @param expressionDigest 表达式摘要（前 64 字符+hash——Q7 不落全文）
 * @param failedUpstream  上游根因字段（仅 UPSTREAM_FAILED 态非空——
 *                        指认是哪个上游字段连累了本字段）
 * @author lvpb
 */
public record FieldError(
        String fieldCode,
        FormulaErrorType errorType,
        String message,
        String expressionDigest,
        @Nullable String failedUpstream) {

    /**
     * 上游级联跳过便捷构造。
     *
     * @param fieldCode     被跳过字段
     * @param failedUpstream 上游根因字段
     * @return 错误对象
     */
    public static FieldError upstream(String fieldCode, String failedUpstream) {
        return new FieldError(fieldCode, FormulaErrorType.UPSTREAM_FAILED,
                "因上游字段 " + failedUpstream + " 失败未计算", "", failedUpstream);
    }
}
