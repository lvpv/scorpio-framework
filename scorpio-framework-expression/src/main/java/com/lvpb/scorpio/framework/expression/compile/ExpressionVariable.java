package com.lvpb.scorpio.framework.expression.compile;

/**
 * 表达式变量（白名单条目：code+类型+可空性）。
 *
 * <p><b>类型校验基础档</b>：type 用于可空性传递与文档化——
 * 不做全静态推导（动态类型引擎上成本>收益；类型错误的运行期异常由
 * 错误模型结构化呈现）。</p>
 *
 * @param code     变量编码（与表达式引用一致）
 * @param type     值类型
 * @param nullable null 值是否合法
 * @author lvpb
 * @since 2026-11-27
 */
public record ExpressionVariable(
        String code,
        ValueType type,
        boolean nullable) {

    /**
     * 值类型枚举（文档化锚——基础档不参与强校验）。
     */
    public enum ValueType {
        /**
         * 字符串
         */
        STRING,
        /**
         * 数字
         */
        NUMBER,
        /**
         * 布尔
         */
        BOOLEAN,
        /**
         * 日期
         */
        DATE,
        /**
         * 列表
         */
        LIST,
        /**
         * Map
         */
        MAP
    }

    /**
     * 便捷构造（不可空 STRING）。
     *
     * @param code 变量编码
     * @return 变量
     */
    public static ExpressionVariable of(String code) {
        return new ExpressionVariable(code, ValueType.STRING, false);
    }

    /**
     * 便捷构造（指定类型）。
     *
     * @param code 变量编码
     * @param type 类型
     * @return 变量
     */
    public static ExpressionVariable of(String code, ValueType type) {
        return new ExpressionVariable(code, type, false);
    }
}