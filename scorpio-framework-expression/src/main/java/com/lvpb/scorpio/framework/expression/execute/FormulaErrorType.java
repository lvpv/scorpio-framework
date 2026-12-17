package com.lvpb.scorpio.framework.expression.execute;

/**
 * 公式错误类型（用户确认命名）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum FormulaErrorType {

    /**
     * 编译失败（防御——编译期已拦截，执行期理论不可见）
     */
    COMPILE_FAILED,

    /**
     * 运行期变量缺失（白名单过了但 env 没给值）
     */
    VARIABLE_MISSING,

    /**
     * 求值本身异常（除零/类型错/函数抛错）
     */
    EXECUTION_FAILED,

    /**
     * 超时中断（真超时双道命中）
     */
    TIMEOUT,

    /**
     * 上游失败级联跳过（只出现在 skipped 清单的错误描述里——
     * 排障直击根因：B 标"因 A 失败未计算"而非"B 的公式有错"）
     */
    UPSTREAM_FAILED
}