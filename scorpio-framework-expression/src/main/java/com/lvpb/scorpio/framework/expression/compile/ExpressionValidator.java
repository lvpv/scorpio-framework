package com.lvpb.scorpio.framework.expression.compile;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * 表达式三重校验器（35 号 Q4——编译期拦截：变量白名单/函数注册表/长度深度）。
 *
 * <p><b>校验次序</b>：预检（长度+危险 token——报错体验层非安全责任）
 * → Aviator 编译（语法+getVariableNames 权威提取）→ 变量白名单校验
 * → 函数注册表校验。未知变量/未知函数编译期失败（错误定位原文——
 * 拼写错误保存公式时暴露，优于运行期异常）。</p>
 *
 * @author lvpb
 */
public class ExpressionValidator {

    /**
     * 危险 token 预检（Q3 极简形态——不承担安全责任只承担报错体验：
     * 编译期报错定位原文比运行期异常友好；层 1/2[空类白名单/Feature
     * 禁用]是硬防线）
     */
    private static final Pattern DANGEROUS_TOKEN = Pattern.compile(
            "\\b(java|javax|jakarta)\\s*\\.|\\b(Runtime|ProcessBuilder|System|Thread|Class)\\b|\\bnew\\s+\\w");

    /**
     * 允许的二元运算符（函数提取后的白名单对照——见 extractFunctions）
     */
    private static final Set<String> KNOWN_NON_FUNCTION_TOKENS = Set.of(
            "string", "math", "seq", "date", "logic");

    private final ScorpioExpressionProperties properties;
    private volatile Set<String> registeredFunctions;

    /**
     * 构造注入。
     *
     * @param properties         配置面
     * @param registeredFunctions 函数注册表（内置+SPI——运行期唯一真相）
     */
    public ExpressionValidator(ScorpioExpressionProperties properties,
                               Set<String> registeredFunctions) {
        this.properties = properties;
        this.registeredFunctions = Set.copyOf(registeredFunctions);
    }

    /**
     * 刷新函数注册表（装配期专用——SPI 函数注册后由装配层刷新快照；
     * 运行期不可再刷[引擎单实例不可变纪律]——volatile 保证装配期
     * 最终一致可见）。
     *
     * @param functions 完整注册表（内置+SPI）
     */
    public void refreshFunctionRegistry(Set<String> functions) {
        this.registeredFunctions = Set.copyOf(functions);
    }

    /**
     * 三重校验入口（编译产物已由引擎产出——本方法校验其变量与函数引用）。
     *
     * @param text          表达式原文
     * @param variableNames Aviator 权威提取的变量集
     * @param scope         变量白名单（随请求现算）
     */
    public void validate(String text, Set<String> variableNames, VariableScope scope) {
        // ③ 长度与预检（报错体验层）
        if (text.length() > properties.getMaxLength()) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        if (DANGEROUS_TOKEN.matcher(text).find()) {
            throw new BusinessException(CoreExceptionCode.DATA_VALIDATION_FAILED);
        }
        // ① 变量白名单（未知变量编译失败——定位到编码）
        for (String variable : variableNames) {
            if (!scope.contains(variable)) {
                throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "未知变量: " + variable, null);
            }
        }
        // ② 函数注册表（文本扫描函数调用形态——与变量提取互补）
        for (String function : extractFunctionTokens(text)) {
            if (!registeredFunctions.contains(function)) {
                throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "未知函数: " + function, null);
            }
        }
    }

    /**
     * 提取函数调用 token（namespace.function( 形态——Aviator 函数调用语法）。
     *
     * <p><b>实现取舍</b>：正则提取调用点而非语法树遍历——Aviator 公开
     * API 不暴露函数调用清单（getVariableNames 只给变量）；正则对
     * {@code xxx.yyy(} 形态的覆盖足够（函数调用与属性访问在 Aviator
     * 语法里可区分：属性访问不带括号）。误报率可接受：把属性链当函数
     * 报未知函数时，校验失败信息会引导修正——fail-closed 方向安全。</p>
     *
     * @param text 表达式原文
     * @return 函数全名集（namespace:function 形态）
     */
    static Set<String> extractFunctionTokens(String text) {
        java.util.Set<String> functions = new java.util.LinkedHashSet<>();
        java.util.regex.Matcher matcher = Pattern.compile(
                "([a-zA-Z_][a-zA-Z0-9_]*)\\.([a-zA-Z_][a-zA-Z0-9_]*)\\s*\\(").matcher(text);
        while (matcher.find()) {
            String namespace = matcher.group(1);
            String function = matcher.group(2);
            // 已知 namespace 才视为函数调用（变量.方法() 形态在白名单世界不存在）
            if (KNOWN_NON_FUNCTION_TOKENS.contains(namespace)) {
                functions.add(namespace + ":" + function);
            }
        }
        return functions;
    }
}
