package com.lvpb.scorpio.framework.expression.compile;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.expression.exception.ExpressionReason;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * 编译期三重校验：长度/危险 token/栈深、变量白名单、函数注册表。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class ExpressionValidator {

    private static final Pattern DANGEROUS_TOKEN = Pattern.compile(
            "\\b(java|javax|jakarta)\\s*\\.|\\b(Runtime|ProcessBuilder|System|Thread|Class)\\b|\\bnew\\s+\\w");

    private static final Set<String> KNOWN_FUNCTION_NAMESPACES = Set.of(
            "string", "math", "seq", "date", "logic");

    private final ScorpioExpressionProperties properties;
    private volatile Set<String> registeredFunctions;

    /**
     * 按配置和当前函数表构造校验器。
     *
     * @param properties 表达式配置
     * @param registeredFunctions 已注册函数
     */
    public ExpressionValidator(ScorpioExpressionProperties properties,
                               Set<String> registeredFunctions) {
        this.properties = properties;
        this.registeredFunctions = Set.copyOf(registeredFunctions);
    }

    /**
     * 替换校验器使用的函数注册表快照。
     *
     * @param functions 函数码集合
     */
    public void refreshFunctionRegistry(Set<String> functions) {
        this.registeredFunctions = Set.copyOf(functions);
    }

    /**
     * 按长度、变量和函数白名单校验表达式文本。
     *
     * @param text 表达式
     * @param variableNames 允许的变量
     * @param scope 变量范围
     */
    public void validate(String text, Set<String> variableNames, VariableScope scope) {
        if (text.length() > properties.getMaxLength()) {
            throw new FrameworkException(ExpressionReason.EXPR_INVALID, "表达式超过长度上限");
        }
        if (DANGEROUS_TOKEN.matcher(text).find()) {
            throw new FrameworkException(ExpressionReason.EXPR_INVALID, "表达式含危险 token");
        }
        int depth = nestingDepth(text);
        if (depth > properties.getMaxStackDepth()) {
            throw new FrameworkException(ExpressionReason.EXPR_DEPTH_EXCEEDED,
                    "嵌套深度 " + depth + " 超过上限 " + properties.getMaxStackDepth());
        }
        for (String variable : variableNames) {
            if (!scope.contains(variable)) {
                throw new FrameworkException(ExpressionReason.EXPR_UNKNOWN_VARIABLE,
                        "未知变量: " + variable);
            }
        }
        for (String function : extractFunctionTokens(text)) {
            if (!registeredFunctions.contains(function)) {
                throw new FrameworkException(ExpressionReason.EXPR_UNKNOWN_FUNCTION,
                        "未知函数: " + function);
            }
        }
    }

    /**
     * 括号嵌套深度（()[]{}），作为 maxStackDepth 的落地校验。
     */
    static int nestingDepth(String text) {
        int depth = 0;
        int max = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(' || c == '[' || c == '{') {
                depth++;
                if (depth > max) {
                    max = depth;
                }
            } else if (c == ')' || c == ']' || c == '}') {
                depth--;
            }
        }
        return max;
    }

    static Set<String> extractFunctionTokens(String text) {
        java.util.Set<String> functions = new java.util.LinkedHashSet<>();
        java.util.regex.Matcher matcher = Pattern.compile(
                "([a-zA-Z_][a-zA-Z0-9_]*)\\.([a-zA-Z_][a-zA-Z0-9_]*)\\s*\\(").matcher(text);
        while (matcher.find()) {
            String namespace = matcher.group(1);
            String function = matcher.group(2);
            if (KNOWN_FUNCTION_NAMESPACES.contains(namespace)) {
                functions.add(namespace + ":" + function);
            }
        }
        return functions;
    }
}