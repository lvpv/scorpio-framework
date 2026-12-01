package com.lvpb.scorpio.framework.expression.constant;

/**
 * expression 模块常量（35 号规格——key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 */
public final class ExpressionConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.expression";

    /**
     * AST 协议版本（35 号 Q2——schemaVersion 锚：前端编辑器升级不破坏
     * 存量公式的迁移通道标识）
     */
    public static final int AST_SCHEMA_VERSION = 1;

    /**
     * 函数命名空间：内置（math/string/date/logic/seq 五系）
     */
    public static final String NAMESPACE_MATH = "math";
    public static final String NAMESPACE_STRING = "string";
    public static final String NAMESPACE_DATE = "date";
    public static final String NAMESPACE_LOGIC = "logic";
    public static final String NAMESPACE_SEQ = "seq";

    private ExpressionConstants() {
    }
}
