package com.lvpb.scorpio.framework.expression.execute;

import java.util.List;
import java.util.Map;

/**
 * 公式集执行结果（三清单+耗时，永不静默 null）。
 *
 * @param computedValues 成功字段值（fieldCode→值——仅成功项）
 * @param errors         失败字段错误清单（per-field）
 * @param skipped        级联跳过清单（每项带 failedUpstream 指认根因）
 * @param elapsedMs      总耗时
 * @author lvpb
 * @since 2026-11-27
 */
public record FormulaExecutionResult(
        Map<String, Object> computedValues,
        List<FieldError> errors,
        List<FieldError> skipped,
        long elapsedMs) {

    /**
     * 是否全成功（STRICT 模式判断锚）。
     *
     * @return true 零错误零跳过
     */
    public boolean allSucceeded() {
        return errors.isEmpty() && skipped.isEmpty();
    }
}