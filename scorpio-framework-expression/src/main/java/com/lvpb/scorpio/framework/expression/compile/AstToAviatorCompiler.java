package com.lvpb.scorpio.framework.expression.compile;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.expression.ast.AstNode;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;

import java.util.StringJoiner;

/**
 * AST→Aviator 编译器（35 号 Q2——前端协议到后端执行目标的翻译层）。
 *
 * <p><b>翻译规则</b>（十节点逐一）：字面量原样/字段引用转变量名/
 * 二元与三元运算符直映射（Aviator 语法同构）/函数调用转
 * {@code namespace.function(args)} 形态/LOOKUP 与 AGGREGATE 转占位函数
 * 调用（{@code __lookup(...)} / {@code __aggregate(...)}——执行引擎在
 * 求值前拦截占位调用转数据 Provider，翻译层只负责结构保持）。</p>
 *
 * <p><b>一致性</b>：文本入口与 AST 入口共用同一编译产物链——AST 编译
 * 产出的 Aviator 文本与手写文本走同一套安全校验（不因入口不同而双标）。</p>
 *
 * @author lvpb
 */
public final class AstToAviatorCompiler {

    /**
     * LOOKUP 占位函数名（执行引擎拦截转 LookupDataProvider）
     */
    public static final String LOOKUP_PLACEHOLDER = "__lookup";

    /**
     * AGGREGATE 占位函数名（执行引擎拦截转 AggregateDataProvider）
     */
    public static final String AGGREGATE_PLACEHOLDER = "__aggregate";

    private AstToAviatorCompiler() {
    }

    /**
     * AST → Aviator 文本。
     *
     * @param node AST 节点
     * @return Aviator 表达式文本
     */
    public static String compile(AstNode node) {
        if (ObjectUtil.isNull(node)) {
            throw new BusinessException(CoreExceptionCode.DATA_VALIDATION_FAILED, "AST 节点为空", null);
        }
        return doCompile(node);
    }

    private static String doCompile(AstNode node) {
        if (node instanceof AstNode.Literal(Object value1)) {
            return literalOf(value1);
        }
        if (node instanceof AstNode.FieldRef(String fieldCode)) {
            return variableOf(fieldCode);
        }
        if (node instanceof AstNode.Unary(String operator, AstNode operand)) {
            return operator + wrap(doCompile(operand));
        }
        if (node instanceof AstNode.Binary(String operator, AstNode left, AstNode right)) {
            return wrap(doCompile(left)) + " " + operator + " "
                    + wrap(doCompile(right));
        }
        if (node instanceof AstNode.Conditional(AstNode condition1, AstNode truePart, AstNode falsePart)) {
            return wrap(doCompile(condition1)) + " ? "
                    + wrap(doCompile(truePart)) + " : "
                    + wrap(doCompile(falsePart));
        }
        if (node instanceof AstNode.FunctionCall(String functionCode, java.util.List<AstNode> arguments)) {
            StringJoiner args = new StringJoiner(", ");
            for (AstNode arg : arguments) {
                args.add(doCompile(arg));
            }
            return functionCode.replace(':', '.') + "(" + args + ")";
        }
        if (node instanceof AstNode.ListLiteral(java.util.List<AstNode> elements1)) {
            StringJoiner elements = new StringJoiner(", ");
            for (AstNode element : elements1) {
                elements.add(doCompile(element));
            }
            return "[" + elements + "]";
        }
        if (node instanceof AstNode.MapLiteral(java.util.Map<String, AstNode> entries1)) {
            StringJoiner entries = new StringJoiner(", ");
            entries1.forEach((key, value) ->
                    entries.add("'" + key + "': " + doCompile(value)));
            return "{" + entries + "}";
        }
        if (node instanceof AstNode.Lookup(String objectCode, String fieldCode, AstNode condition1)) {
            String condition = ObjectUtil.isNull(condition1) ? "nil"
                    : doCompile(condition1);
            return LOOKUP_PLACEHOLDER + "('" + objectCode + "', '"
                    + fieldCode + "', " + condition + ")";
        }
        if (node instanceof AstNode.Aggregate(String relationCode, String fieldCode, String aggregateFn)) {
            return AGGREGATE_PLACEHOLDER + "('" + relationCode + "', '"
                    + fieldCode + "', '" + aggregateFn + "')";
        }
        throw new BusinessException(CoreExceptionCode.DATA_VALIDATION_FAILED, "未知 AST 节点: " + node.getClass().getSimpleName(), null);
    }

    /**
     * 字面量转文本（字符串加单引号；null 转 nil）。
     */
    private static String literalOf(Object value) {
        if (ObjectUtil.isNull(value)) {
            return "nil";
        }
        if (value instanceof String s) {
            return "'" + s.replace("'", "\\'") + "'";
        }
        return String.valueOf(value);
    }

    /**
     * 字段编码转变量名（Aviator 变量名约束：字母数字下划线——非法字符
     * 下划线转义；低代码 fieldCode 通常是合法标识符，防御性转义）。
     */
    private static String variableOf(String fieldCode) {
        String safe = fieldCode.replaceAll("[^a-zA-Z0-9_]", "_");
        if (safe.isEmpty() || Character.isDigit(safe.charAt(0))) {
            safe = "_" + safe;
        }
        return safe;
    }

    /**
     * 子表达式包装（复合子节点加括号保优先级——简单节点原样返回）。
     */
    private static String wrap(String text) {
        if (text.startsWith("(") && text.endsWith(")")) {
            return text;
        }
        if (text.contains(" ") || text.contains("?")) {
            return "(" + text + ")";
        }
        return text;
    }
}
