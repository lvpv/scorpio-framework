package com.lvpb.scorpio.framework.expression.service;

import cn.hutool.core.util.ObjectUtil;
import com.googlecode.aviator.Expression;
import com.lvpb.scorpio.framework.expression.compile.AstToAviatorCompiler;
import com.lvpb.scorpio.framework.expression.compile.CompileCache;
import com.lvpb.scorpio.framework.expression.compile.ExpressionValidator;
import com.lvpb.scorpio.framework.expression.compile.VariableScope;
import com.lvpb.scorpio.framework.expression.ast.AstNode;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.expression.engine.SandboxedAviatorEngine;

import java.util.HashSet;
import java.util.Map;

/**
 * 单表达式求值入口（35 号 Q8 四件套之④——临时公式/无依赖场景不经 FormulaSet）。
 *
 * <p><b>双入口同校验</b>（Q2）：文本与 AST 走同一编译产物链+同一三重
 * 校验——不因入口不同而双标。AST 入口先经 {@link AstToAviatorCompiler}
 * 翻译为文本后与文本入口合流。</p>
 *
 * @author lvpb
 */
public class ExpressionService {

    private final SandboxedAviatorEngine engine;
    private final ExpressionValidator validator;
    private final CompileCache compileCache;
    private final ScorpioExpressionProperties properties;
    private final long functionSetVersion;

    /**
     * 构造注入。
     *
     * @param engine             沙箱引擎
     * @param validator          三重校验器
     * @param compileCache       编译缓存
     * @param properties         配置面
     * @param functionSetVersion 函数集版本
     */
    public ExpressionService(SandboxedAviatorEngine engine, ExpressionValidator validator,
                             CompileCache compileCache, ScorpioExpressionProperties properties,
                             long functionSetVersion) {
        this.engine = engine;
        this.validator = validator;
        this.compileCache = compileCache;
        this.properties = properties;
        this.functionSetVersion = functionSetVersion;
    }

    /**
     * 文本求值（高级入口——同一套安全校验）。
     *
     * @param text  Aviator 表达式文本
     * @param scope 变量白名单（随请求现算）
     * @param env   变量值
     * @return 求值结果
     */
    public Object evaluate(String text, VariableScope scope, Map<String, Object> env) {
        Expression expression = compileWithCache(text, scope);
        return engine.execute(expression, env);
    }

    /**
     * AST 求值（前端编辑器协议入口——AST 先翻译为文本再合流同校验链）。
     *
     * @param node  AST 节点
     * @param scope 变量白名单
     * @param env   变量值
     * @return 求值结果
     */
    public Object evaluate(AstNode node, VariableScope scope, Map<String, Object> env) {
        return evaluate(AstToAviatorCompiler.compile(node), scope, env);
    }

    /**
     * 便捷校验（不执行——发布前预检用）。
     *
     * @param text  表达式文本
     * @param scope 变量白名单
     */
    public void validate(String text, VariableScope scope) {
        Expression expression = engine.compile(text);
        validator.validate(text, new HashSet<>(expression.getVariableNames()), scope);
    }

    private Expression compileWithCache(String text, VariableScope scope) {
        String cacheKey = CompileCache.keyOf(text, functionSetVersion,
                scope.fingerprint(), configFingerprint());
        Expression cached = compileCache.get(cacheKey);
        if (ObjectUtil.isNotNull(cached)) {
            return cached;
        }
        Expression expression = engine.compile(text);
        validator.validate(text, new HashSet<>(expression.getVariableNames()), scope);
        compileCache.put(cacheKey, expression);
        return expression;
    }

    private String configFingerprint() {
        return properties.getTimeout() + ":" + properties.getMaxLoopCount()
                + ":" + properties.getMaxStackDepth();
    }
}
