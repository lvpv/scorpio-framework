package com.lvpb.scorpio.framework.expression.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.expression.compile.CompileCache;
import com.lvpb.scorpio.framework.expression.compile.ExpressionValidator;
import com.lvpb.scorpio.framework.expression.constant.ExpressionConstants;
import com.lvpb.scorpio.framework.expression.engine.BuiltinFunctions;
import com.lvpb.scorpio.framework.expression.engine.SandboxedAviatorEngine;
import com.lvpb.scorpio.framework.expression.exception.ExpressionReason;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionEngine;
import com.lvpb.scorpio.framework.expression.graph.FormulaSetAssembler;
import com.lvpb.scorpio.framework.expression.service.ExpressionService;
import com.lvpb.scorpio.framework.expression.service.FormExpressionFacade;
import com.lvpb.scorpio.framework.expression.spi.FormulaFunctionProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 沙箱表达式引擎与公式执行自动装配。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = ExpressionConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioExpressionProperties.class)
public class ScorpioExpressionAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioExpressionProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties         配置面
     */
    public ScorpioExpressionAutoConfiguration(ApplicationContext applicationContext,
                                              ScorpioExpressionProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 沙箱引擎（模块私有单实例——构造期五层锁定）。
     *
     * @return 引擎
     */
    @Bean
    @ConditionalOnMissingBean
    public SandboxedAviatorEngine sandboxedAviatorEngine() {
        return new SandboxedAviatorEngine(properties);
    }

    /**
     * 三重校验器（函数注册表快照注入——运行期唯一真相）。
     *
     * @param engine 引擎（取注册表）
     * @return 校验器
     */
    @Bean
    @ConditionalOnMissingBean
    public ExpressionValidator expressionValidator(SandboxedAviatorEngine engine) {
        return new ExpressionValidator(properties, builtinFunctionCodes());
    }

    /**
     * 编译缓存（四元 key LRU+计数器）。
     *
     * @return 缓存
     */
    @Bean
    @ConditionalOnMissingBean
    public CompileCache expressionCompileCache() {
        return new CompileCache(properties);
    }

    /**
     * 公式集组装器。
     *
     * @param engine 引擎
     * @param validator 校验器
     * @param cache 缓存
     * @return 组装器
     */
    @Bean
    @ConditionalOnMissingBean
    public FormulaSetAssembler formulaSetAssembler(SandboxedAviatorEngine engine,
                                                   ExpressionValidator validator,
                                                   CompileCache cache) {
        return new FormulaSetAssembler(engine, validator, cache, properties,
                functionSetVersion());
    }

    /**
     * 公式执行引擎。
     *
     * @param engine 引擎
     * @return 执行器
     */
    @Bean
    @ConditionalOnMissingBean
    public FormulaExecutionEngine formulaExecutionEngine(SandboxedAviatorEngine engine) {
        return new FormulaExecutionEngine(engine, properties);
    }

    /**
     * 单表达式求值入口。
     *
     * @param engine 引擎
     * @param validator 校验器
     * @param cache 缓存
     * @return 入口
     */
    @Bean
    @ConditionalOnMissingBean
    public ExpressionService expressionService(SandboxedAviatorEngine engine,
                                               ExpressionValidator validator,
                                               CompileCache cache) {
        return new ExpressionService(engine, validator, cache, properties, functionSetVersion());
    }

    /**
     * 表单表达式入口。
     *
     * @param assembler 公式集组装
     * @param executionEngine 执行引擎
     * @return 门面
     */
    @Bean
    @ConditionalOnMissingBean
    public FormExpressionFacade formExpressionFacade(FormulaSetAssembler assembler,
                                                     FormulaExecutionEngine executionEngine) {
        return new FormExpressionFacade(assembler, executionEngine);
    }

    /**
     * 启动收口：内置+SPI 函数注册（装配期一次性锁定）+ 自知。
     */
    @Override
    public void afterSingletonsInstantiated() {
        SandboxedAviatorEngine engine = applicationContext.getBean(SandboxedAviatorEngine.class);
        // 内置 ~25 注册（math 系必要补齐——沙箱内原生静态不可用）
        BuiltinFunctions.registerAll(engine);
        // SPI 函数注册（业务 Provider → Aviator 桥——code 撞车 fail-fast）
        List<FormulaFunctionProvider> providers = applicationContext.getBeanProvider(
                        FormulaFunctionProvider.class).orderedStream().toList();
        Set<String> registered = builtinFunctionCodes();
        for (FormulaFunctionProvider provider : providers) {
            for (FormulaFunctionProvider.FunctionDefinition definition : provider.definitions()) {
                String callName = provider.namespace() + "." + definition.code();
                String registryKey = provider.namespace() + ":" + definition.code();
                if (registered.contains(registryKey)) {
                    throw new FrameworkException(ExpressionReason.EXPR_FUNCTION_CONFLICT, "函数注册冲突: " + registryKey);
                }
                registerSpiFunction(engine, provider, callName, definition.code());
                registered.add(registryKey);
            }
        }
        // 校验器更新注册表快照（SPI 注册后刷新——保持运行期唯一真相）
        ExpressionValidator validator = applicationContext.getBean(ExpressionValidator.class);
        validator.refreshFunctionRegistry(registered);
        logSelfAwareness(providers, registered);
    }

    /**
     * SPI 函数桥注册（invoke 直调——零反射）。
     */
    private void registerSpiFunction(SandboxedAviatorEngine engine, FormulaFunctionProvider provider,
                                     String callName, String functionCode) {
        engine.instance().addFunction(new com.googlecode.aviator.runtime.function.AbstractFunction() {
            /**
             * SPI 函数在 Aviator 中的名字。
             *
             * @return 命名空间加函数码
             */
            @Override
            public String getName() {
                return callName;
            }

            /**
             * 单参数调用，把结果转成 Aviator 值。
             *
             * @param env 执行环境
             * @param arg1 参数
             * @return 函数结果
             */
            @Override
            public com.googlecode.aviator.runtime.type.AviatorObject call(
                    java.util.Map<String, Object> env,
                    com.googlecode.aviator.runtime.type.AviatorObject arg1) {
                return spiResult(provider.invoke(functionCode, List.of(arg1.getValue(env))));
            }

            /**
             * 双参数调用，把结果转成 Aviator 值。
             *
             * @param env 执行环境
             * @param arg1 第一参数
             * @param arg2 第二参数
             * @return 函数结果
             */
            @Override
            public com.googlecode.aviator.runtime.type.AviatorObject call(
                    java.util.Map<String, Object> env,
                    com.googlecode.aviator.runtime.type.AviatorObject arg1,
                    com.googlecode.aviator.runtime.type.AviatorObject arg2) {
                return spiResult(provider.invoke(functionCode,
                        List.of(arg1.getValue(env), arg2.getValue(env))));
            }

            /**
             * 三参数调用，把结果转成 Aviator 值。
             *
             * @param env 执行环境
             * @param arg1 第一参数
             * @param arg2 第二参数
             * @param arg3 第三参数
             * @return 函数结果
             */
            @Override
            public com.googlecode.aviator.runtime.type.AviatorObject call(
                    java.util.Map<String, Object> env,
                    com.googlecode.aviator.runtime.type.AviatorObject arg1,
                    com.googlecode.aviator.runtime.type.AviatorObject arg2,
                    com.googlecode.aviator.runtime.type.AviatorObject arg3) {
                return spiResult(provider.invoke(functionCode,
                        List.of(arg1.getValue(env), arg2.getValue(env), arg3.getValue(env))));
            }
        });
    }

    /**
     * SPI 返回值适配（Java → Aviator）。
     */
    private com.googlecode.aviator.runtime.type.AviatorObject spiResult(Object value) {
        if (Objects.isNull(value)) {
            return com.googlecode.aviator.runtime.type.AviatorNil.NIL;
        }
        if (value instanceof Number number) {
            if (number instanceof Long || number instanceof Integer) {
                return com.googlecode.aviator.runtime.type.AviatorLong.valueOf(number.longValue());
            }
            return com.googlecode.aviator.runtime.type.AviatorDouble.valueOf(number.doubleValue());
        }
        if (value instanceof Boolean b) {
            return b ? com.googlecode.aviator.runtime.type.AviatorBoolean.TRUE
                    : com.googlecode.aviator.runtime.type.AviatorBoolean.FALSE;
        }
        return new com.googlecode.aviator.runtime.type.AviatorString(String.valueOf(value));
    }

    /**
     * 内置函数码集（math:string:date:logic:seq 二十五系）。
     */
    private Set<String> builtinFunctionCodes() {
        Set<String> codes = new HashSet<>();
        String[][] builtin = {
                {"math", "abs", "round", "floor", "ceil", "max", "min", "pow", "sqrt"},
                {"string", "length", "contains", "startsWith", "endsWith", "indexOf", "replace", "substring"},
                {"date", "now", "today", "diffDays", "addDays"},
                {"logic", "if", "coalesce", "isEmpty"},
                {"seq", "list", "set", "map"}
        };
        for (String[] group : builtin) {
            String namespace = group[0];
            for (int i = 1; i < group.length; i++) {
                codes.add(namespace + ":" + group[i]);
            }
        }
        return codes;
    }

    /**
     * 函数集版本（四元 key 之一——当前启动期锁定恒为 1；热替换将来形态预留）。
     */
    private long functionSetVersion() {
        return 1L;
    }

    /**
     * 自知（启动日志——沙箱形态/函数三层计数/LRU 容量）。
     */
    private void logSelfAwareness(List<FormulaFunctionProvider> providers, Set<String> registered) {
        log.info("[scorpio] expression 已装配（沙箱: 五层[空类白名单+六 Feature+真超时双道+循环上限+未知变量显式错] | "
                        + "内置函数: {} | SPI 函数: {} 个 Provider 共 {} | 编译缓存: LRU {} | 超时: {} | trace: {}）",
                builtinFunctionCodes().size(), providers.size(),
                registered.size() - builtinFunctionCodes().size(),
                properties.getCacheMaxSize(), properties.getTimeout(),
                properties.getTrace().isEnabled() ? "开" : "关");
    }
}