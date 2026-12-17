package com.lvpb.scorpio.framework.expression.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * expression 机制与求值失败原因。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum ExpressionReason implements FrameworkReason {

    EXPR_COMPILE_FAILED("表达式编译失败"),
    EXPR_INVALID("表达式非法"),
    EXPR_UNKNOWN_VARIABLE("未知变量"),
    EXPR_UNKNOWN_FUNCTION("未知函数"),
    EXPR_DEPTH_EXCEEDED("嵌套或依赖深度超限"),
    EXPR_CYCLE("公式循环依赖"),
    EXPR_TIMEOUT("表达式执行超时"),
    EXPR_EXECUTION_FAILED("表达式执行失败"),
    EXPR_STRICT_FAILED("严格模式公式执行失败"),
    EXPR_PROVIDER_MISSING("数据 Provider 未注册"),
    EXPR_FUNCTION_CONFLICT("函数注册冲突");

    private final String message;

    ExpressionReason(String message) {
        this.message = message;
    }

    /**
     * 失败原因所属模块的短名。
     *
     * @return 模块短名
     */
    @Override
    public String module() {
        return "expression";
    }

    /**
     * 稳定原因名，取枚举常量名。
     *
     * @return 原因名
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 给人和日志看的说明。
     *
     * @return 可读说明
     */
    @Override
    public String message() {
        return message;
    }
}