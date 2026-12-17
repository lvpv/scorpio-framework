package com.lvpb.scorpio.framework.expression.execute;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.expression.engine.SandboxedAviatorEngine;
import com.lvpb.scorpio.framework.expression.exception.ExpressionReason;
import com.lvpb.scorpio.framework.expression.spi.AggregateDataProvider;
import com.lvpb.scorpio.framework.expression.spi.LookupDataProvider;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 公式执行引擎（拓扑执行+STRICT/LENIENT 双模式）。
 *
 * <p><b>执行循环</b>：按拓扑序逐条求值（编译期已定序——运行期纯消费
 * 零环检测）；失败进 errors；LENIENT 下依赖失败者的字段进 skipped
 * （UPSTREAM_FAILED 指认根因）；<b>出错字段旧值保持</b>（target 不写回
 * ——不覆盖用户已填值）；<b>永不静默 null</b>。</p>
 *
 * <p><b>模式由调用方逐次传</b>（非全局配置）：保存链路 STRICT（任一
 * 失败中止抛异常带全部错误清单）、渲染链路 LENIENT（继续算其他字段）。</p>
 *
 * <p><b>LOOKUP/AGGREGATE 占位拦截</b>：AstToAviatorCompiler 产出的
 * {@code __lookup(...)} / {@code __aggregate(...)} 调用在求值前经变量
 * 预解析转数据 Provider——本实现以"求值前展开"形态落地（占位函数在
 * env 注入闭包函数——求值时直调 Provider）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
public class FormulaExecutionEngine {

    /**
     * 执行模式（调用方逐次传，引擎不猜场景）。
     */
    public enum Mode {
        /**
         * 严格：任一失败中止（保存/提交/流程场景）
         */
        STRICT,
        /**
         * 宽松：失败字段记错继续（渲染场景——永不静默 null）
         */
        LENIENT
    }

    private final SandboxedAviatorEngine engine;
    private final ScorpioExpressionProperties properties;

    /**
     * 构造注入。
     *
     * @param engine     沙箱引擎
     * @param properties 配置面
     */
    public FormulaExecutionEngine(SandboxedAviatorEngine engine,
                                  ScorpioExpressionProperties properties) {
        this.engine = engine;
        this.properties = properties;
    }

    /**
     * 公式集执行。
     *
     * @param set     公式集（组装期已拓扑排序+编译）
     * @param context 执行上下文（变量+Provider）
     * @param mode    执行模式（STRICT/LENIENT——调用方逐次传）
     * @return 执行结果（三清单+耗时）
     */
    public FormulaExecutionResult execute(FormulaSet set, FormulaExecutionContext context, Mode mode) {
        long start = System.currentTimeMillis();
        Map<String, Object> env = context.mutableEnv();
        // LOOKUP/AGGREGATE 占位函数注入（env 闭包——求值时直调 Provider）
        injectPlaceholderFunctions(env, context);
        Map<String, Object> computed = new HashMap<>();
        List<FieldError> errors = new ArrayList<>();
        List<FieldError> skipped = new ArrayList<>();
        List<String> failedFields = new ArrayList<>();
        for (String fieldCode : set.topologicalOrder()) {
            FormulaSet.FormulaBinding binding = set.bindings().get(fieldCode);
            if (Objects.isNull(binding)) {
                continue;
            }
            // LENIENT 级联跳过：依赖字段已失败 → UPSTREAM_FAILED（根因指认）
            String upstream = firstFailedDependency(binding.dependsOn(), failedFields);
            if (Objects.nonNull(upstream)) {
                skipped.add(FieldError.upstream(fieldCode, upstream));
                failedFields.add(fieldCode);
                continue;
            }
            try {
                Object value = engine.execute(binding.expression(), env);
                env.put(fieldCode, value);       // 下游公式的输入
                computed.put(fieldCode, value);  // 结果清单
            } catch (FrameworkException e) {
                FieldError error = toFieldError(fieldCode, binding, e);
                errors.add(error);
                failedFields.add(fieldCode);
                if (mode == Mode.STRICT) {
                    // 严格模式：中止后续（带已完成结果+错误清单）
                    throw new FrameworkException(ExpressionReason.EXPR_STRICT_FAILED,
                            strictMessage(errors, skipped));
                }
            }
        }
        long elapsed = System.currentTimeMillis() - start;
        if (properties.getTrace().isEnabled()) {
            log.info("[scorpio][expression] 公式集执行: formVersion={} fields={} errors={} skipped={} elapsed={}ms",
                    set.formVersion(), set.bindings().size(), errors.size(), skipped.size(), elapsed);
        }
        return new FormulaExecutionResult(computed, errors, skipped, elapsed);
    }

    /**
     * 占位函数注入（LOOKUP/AGGREGATE——env 闭包形态，求值时直调 Provider）。
     */
    private void injectPlaceholderFunctions(Map<String, Object> env, FormulaExecutionContext context) {
        LookupDataProvider lookup = context.lookupProvider();
        AggregateDataProvider aggregate = context.aggregateProvider();
        // Aviator 函数调用 env 形态：变量名 → AviatorFunction 实例
        env.put("__lookup", new com.googlecode.aviator.runtime.function.AbstractFunction() {
            /**
             * LOOKUP 占位函数名。
             *
             * @return __lookup
             */
            @Override
            public String getName() {
                return "__lookup";
            }

            /**
             * 按对象、字段和条件调用 LOOKUP。未注册 Provider 时失败。
             *
             * @param evalEnv 执行环境
             * @param objectCode 对象编码
             * @param fieldCode 字段编码
             * @param condition 条件
             * @return 查询结果
             */
            @Override
            public com.googlecode.aviator.runtime.type.AviatorObject call(
                    Map<String, Object> evalEnv,
                    com.googlecode.aviator.runtime.type.AviatorObject objectCode,
                    com.googlecode.aviator.runtime.type.AviatorObject fieldCode,
                    com.googlecode.aviator.runtime.type.AviatorObject condition) {
                if (Objects.isNull(lookup)) {
                    throw new FrameworkException(ExpressionReason.EXPR_PROVIDER_MISSING, "LOOKUP Provider 未注册");
                }
                Object result = lookup.lookup(new LookupDataProvider.LookupRequest(
                        String.valueOf(objectCode.getValue(evalEnv)),
                        String.valueOf(fieldCode.getValue(evalEnv)),
                        condition.getValue(evalEnv)));
                return toAviator(result);
            }
        });
        env.put("__aggregate", new com.googlecode.aviator.runtime.function.AbstractFunction() {
            /**
             * AGGREGATE 占位函数名。
             *
             * @return __aggregate
             */
            @Override
            public String getName() {
                return "__aggregate";
            }

            /**
             * 按关联、字段和聚合函数调用 AGGREGATE。未注册 Provider 时失败。
             *
             * @param evalEnv 执行环境
             * @param relationCode 关联编码
             * @param fieldCode 字段编码
             * @param aggregateFn 聚合函数
             * @return 聚合结果
             */
            @Override
            public com.googlecode.aviator.runtime.type.AviatorObject call(
                    Map<String, Object> evalEnv,
                    com.googlecode.aviator.runtime.type.AviatorObject relationCode,
                    com.googlecode.aviator.runtime.type.AviatorObject fieldCode,
                    com.googlecode.aviator.runtime.type.AviatorObject aggregateFn) {
                if (Objects.isNull(aggregate)) {
                    throw new FrameworkException(ExpressionReason.EXPR_PROVIDER_MISSING, "AGGREGATE Provider 未注册");
                }
                Object result = aggregate.aggregate(new AggregateDataProvider.AggregateRequest(
                        String.valueOf(relationCode.getValue(evalEnv)),
                        String.valueOf(fieldCode.getValue(evalEnv)),
                        String.valueOf(aggregateFn.getValue(evalEnv))));
                return toAviator(result);
            }
        });
    }

    /**
     * Java 值转 Aviator 值（Provider 返回值适配）。
     */
    private com.googlecode.aviator.runtime.type.AviatorObject toAviator(Object value) {
        if (Objects.isNull(value)) {
            return com.googlecode.aviator.runtime.type.AviatorNil.NIL;
        }
        if (value instanceof Number number) {
            if (number instanceof Long || number instanceof Integer) {
                return com.googlecode.aviator.runtime.type.AviatorLong.valueOf(number.longValue());
            }
            return com.googlecode.aviator.runtime.type.AviatorDouble.valueOf(number.doubleValue());
        }
        if (value instanceof Boolean b) {
            return b ? com.googlecode.aviator.runtime.type.AviatorBoolean.TRUE
                    : com.googlecode.aviator.runtime.type.AviatorBoolean.FALSE;
        }
        return new com.googlecode.aviator.runtime.type.AviatorString(String.valueOf(value));
    }

    /**
     * 依赖集与失败清单交集（首个命中——根因指认）。
     */
    private String firstFailedDependency(java.util.Set<String> dependsOn, List<String> failedFields) {
        for (String failed : failedFields) {
            if (dependsOn.contains(failed)) {
                return failed;
            }
        }
        return null;
    }

    /**
     * 异常转字段错误（错误码→错误类型映射——long 码用 if 链[switch 不支持
     * long selector]）。
     */
    private FieldError toFieldError(String fieldCode, FormulaSet.FormulaBinding binding,
                                    FrameworkException exception) {
        String message = exception.getMessage();
        FormulaErrorType type;
        ExpressionReason reason = exception.getReason() instanceof ExpressionReason r ? r : null;
        if (reason == ExpressionReason.EXPR_TIMEOUT || (Objects.nonNull(message) && message.contains("超时"))) {
            type = FormulaErrorType.TIMEOUT;
        } else if (reason == ExpressionReason.EXPR_UNKNOWN_VARIABLE
                || (Objects.nonNull(message) && (message.contains("未声明的变量") || message.contains("未知变量")))) {
            type = FormulaErrorType.VARIABLE_MISSING;
        } else {
            type = FormulaErrorType.EXECUTION_FAILED;
        }
        return new FieldError(fieldCode, type, message, binding.digest(), null);
    }

    /**
     * STRICT 中止消息（错误与跳过摘要——不落敏感值）。
     */
    private String strictMessage(List<FieldError> errors, List<FieldError> skipped) {
        StringBuilder message = new StringBuilder("公式执行失败（严格模式）: ");
        for (FieldError error : errors) {
            message.append('[').append(error.fieldCode()).append(' ')
                    .append(error.errorType()).append(' ').append(error.message()).append("] ");
        }
        for (FieldError skip : skipped) {
            message.append('[').append(skip.fieldCode()).append(" 因上游失败跳过] ");
        }
        return message.toString().trim();
    }
}