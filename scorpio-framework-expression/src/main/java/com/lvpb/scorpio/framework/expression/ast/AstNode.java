package com.lvpb.scorpio.framework.expression.ast;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import java.util.List;
import java.util.Map;

/**
 * 表达式 AST 十节点模型（前后端统一协议，schemaVersion 锚）。
 *
 * <p><b>设计语义</b>：sealed 接口收口十形态（编译器 exhaustively 处理——
 * 新节点类型加入时编译器强制覆盖）；前端编辑器产出 AST JSON（{@link
 * AstToJsonCodec} 协议——nodeKind 判别字段自包装，不依赖 Jackson 多态
 * 特性）→ 后端还原 → AstToAviatorCompiler 编译。<b>文本表达式保留为
 * 降级入口</b>（同一套安全校验——不绕过白名单/函数注册表）。</p>
 *
 * <p><b>字段引用规范</b>（对照卡 5.2）：FieldRef 带 fieldCode——跨对象
 * 引用经 objectCode 显式化（Lookup 节点）；函数引用带 functionCode。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public sealed interface AstNode permits
        AstNode.Literal, AstNode.FieldRef, AstNode.Unary, AstNode.Binary,
        AstNode.Conditional, AstNode.FunctionCall, AstNode.ListLiteral,
        AstNode.MapLiteral, AstNode.Lookup, AstNode.Aggregate {

    /**
     * 序列化为协议 JSON（经 Codec——nodeKind 判别字段自包装）。
     *
     * @return JSON 文本
     */
    default String toJson() {
        return JsonUtils.toJson(AstToJsonCodec.encode(this));
    }

    /**
     * 从协议 JSON 还原节点（经 Codec）。
     *
     * @param json 协议 JSON
     * @return AST 节点
     */
    static AstNode fromJson(String json) {
        return AstToJsonCodec.decode(json);
    }

    /**
     * 字面量（数字/字符串/布尔/null）。
     *
     * @param value 字面值（String/Number/Boolean/null）
     */
    record Literal(Object value) implements AstNode {
    }

    /**
     * 字段引用（变量）。
     *
     * @param fieldCode 字段编码（与 VariableScope 白名单 code 对齐）
     */
    record FieldRef(String fieldCode) implements AstNode {
    }

    /**
     * 一元运算（!/-）。
     *
     * @param operator 运算符（"!" 或 "-"）
     * @param operand  操作数
     */
    record Unary(String operator, AstNode operand) implements AstNode {
    }

    /**
     * 二元运算（算术/比较/逻辑）。
     *
     * @param operator 运算符（+ - * / % &gt; &lt; &gt;= &lt;= == != &amp;&amp; ||）
     * @param left     左操作数
     * @param right    右操作数
     */
    record Binary(String operator, AstNode left, AstNode right) implements AstNode {
    }

    /**
     * 三元条件（a ? b : c）。
     *
     * @param condition 条件
     * @param truePart  真分支
     * @param falsePart 假分支
     */
    record Conditional(AstNode condition, AstNode truePart, AstNode falsePart) implements AstNode {
    }

    /**
     * 函数调用。
     *
     * @param functionCode 函数编码（namespace:function 形态——三层结构之一）
     * @param arguments    参数列表
     */
    record FunctionCall(String functionCode, List<AstNode> arguments) implements AstNode {
    }

    /**
     * 列表字面量（[1, 2, 3]）。
     *
     * @param elements 元素列表
     */
    record ListLiteral(List<AstNode> elements) implements AstNode {
    }

    /**
     * Map 字面量（{key: value}）。
     *
     * @param entries 键值对（key 为字符串字面量）
     */
    record MapLiteral(Map<String, AstNode> entries) implements AstNode {
    }

    /**
     * 跨对象取值（LOOKUP 公式）。
     *
     * @param objectCode 关联对象编码
     * @param fieldCode  取值字段编码
     * @param condition  关联条件（可选——null 为按主键）
     */
    record Lookup(String objectCode, String fieldCode, AstNode condition) implements AstNode {
    }

    /**
     * 子表聚合（AGGREGATE 公式）。
     *
     * @param relationCode 子表关系编码
     * @param fieldCode    聚合字段编码
     * @param aggregateFn  聚合函数（SUM/COUNT/AVG/MAX/MIN）
     */
    record Aggregate(String relationCode, String fieldCode, String aggregateFn) implements AstNode {
    }
}