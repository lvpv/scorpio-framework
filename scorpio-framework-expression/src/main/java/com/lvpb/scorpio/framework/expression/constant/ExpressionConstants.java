package com.lvpb.scorpio.framework.expression.constant;

/**
 * 表达式模块常量。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public final class ExpressionConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.expression";

    /**
     * AST 协议版本，供存量公式识别。
     */
    public static final int AST_SCHEMA_VERSION = 1;

    /** 数学函数命名空间。 */
    public static final String NAMESPACE_MATH = "math";

    /** 字符串函数命名空间。 */
    public static final String NAMESPACE_STRING = "string";

    /** 日期函数命名空间。 */
    public static final String NAMESPACE_DATE = "date";

    /** 逻辑函数命名空间。 */
    public static final String NAMESPACE_LOGIC = "logic";

    /** 序列函数命名空间。 */
    public static final String NAMESPACE_SEQ = "seq";

    private ExpressionConstants() {
    }
}