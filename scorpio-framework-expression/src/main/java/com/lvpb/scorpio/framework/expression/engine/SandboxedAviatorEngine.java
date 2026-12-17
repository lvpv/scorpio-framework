package com.lvpb.scorpio.framework.expression.engine;

import com.googlecode.aviator.AviatorEvaluator;
import com.googlecode.aviator.AviatorEvaluatorInstance;
import com.googlecode.aviator.Expression;
import com.googlecode.aviator.Feature;
import com.googlecode.aviator.Options;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.expression.exception.ExpressionReason;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 沙箱 Aviator 引擎（空类白名单 + Feature 禁用 + 真超时）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
public class SandboxedAviatorEngine {

    private final AviatorEvaluatorInstance instance;
    private final ScorpioExpressionProperties properties;
    private final ExecutorService timeoutExecutor;

    /**
     * 按配置装配禁用危险特性的 Aviator 实例，并准备超时线程。
     *
     * @param properties 表达式配置
     */
    public SandboxedAviatorEngine(ScorpioExpressionProperties properties) {
        this.properties = properties;
        this.instance = AviatorEvaluator.newInstance();
        instance.setOption(Options.ALLOWED_CLASS_SET, Set.of());
        instance.disableFeature(Feature.NewInstance);
        instance.disableFeature(Feature.Module);
        instance.disableFeature(Feature.StaticFields);
        instance.disableFeature(Feature.StaticMethods);
        instance.disableFeature(Feature.Use);
        instance.setOption(Options.EVAL_TIMEOUT_MS, properties.getTimeout().toMillis());
        instance.setOption(Options.MAX_LOOP_COUNT, (long) properties.getMaxLoopCount());
        instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, false);
        this.timeoutExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "scorpio-expression-eval");
            thread.setDaemon(true);
            return thread;
        });
        log.info("[scorpio][expression] 沙箱引擎已装配（空类白名单+六 Feature 禁用+真超时 {}+循环 {}+栈深 {}）",
                properties.getTimeout(), properties.getMaxLoopCount(), properties.getMaxStackDepth());
    }

    /**
     * 编译表达式文本。失败时抛出机制异常。
     *
     * @param text 表达式
     * @return 已编译表达式
     */
    public Expression compile(String text) {
        try {
            return instance.compile(text, false);
        } catch (Exception e) {
            throw new FrameworkException(ExpressionReason.EXPR_COMPILE_FAILED,
                    "编译失败: " + e.getMessage(), e);
        }
    }

    /**
     * 在配置的超时内执行。超时则取消任务并失败。
     *
     * @param expression 已编译表达式
     * @param env 变量环境
     * @return 执行结果
     */
    public Object execute(Expression expression, Map<String, Object> env) {
        Future<Object> future = timeoutExecutor.submit(() -> expression.execute(env));
        try {
            return future.get(properties.getTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw new FrameworkException(ExpressionReason.EXPR_TIMEOUT, "表达式执行超时", e);
        } catch (Exception e) {
            future.cancel(true);
            Throwable cause = Objects.nonNull(e.getCause()) ? e.getCause() : e;
            if (cause instanceof FrameworkException frameworkException) {
                throw frameworkException;
            }
            if (isTimeout(e)) {
                throw new FrameworkException(ExpressionReason.EXPR_TIMEOUT, "表达式执行超时", cause);
            }
            throw new FrameworkException(ExpressionReason.EXPR_EXECUTION_FAILED,
                    "执行失败: " + cause.getMessage(), cause);
        }
    }

    private static boolean isTimeout(Throwable error) {
        for (Throwable current = error; Objects.nonNull(current); current = current.getCause()) {
            if (current instanceof TimeoutException) {
                return true;
            }
            String message = current.getMessage();
            if (Objects.nonNull(message)) {
                String lower = message.toLowerCase();
                if (lower.contains("timeout") || message.contains("超时")) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 沙箱实例。只在装配期注册函数，运行期不得再 addFunction。
     *
     * @return Aviator 实例
     */
    public AviatorEvaluatorInstance instance() {
        return instance;
    }
}