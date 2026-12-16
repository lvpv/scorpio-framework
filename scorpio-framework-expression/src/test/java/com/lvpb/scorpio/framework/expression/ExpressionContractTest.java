package com.lvpb.scorpio.framework.expression;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.expression.compile.CompileCache;
import com.lvpb.scorpio.framework.expression.compile.ExpressionValidator;
import com.lvpb.scorpio.framework.expression.compile.ExpressionVariable;
import com.lvpb.scorpio.framework.expression.compile.VariableScope;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionAutoConfiguration;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.expression.engine.BuiltinFunctions;
import com.lvpb.scorpio.framework.expression.engine.SandboxedAviatorEngine;
import com.lvpb.scorpio.framework.expression.exception.ExpressionReason;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionContext;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionEngine;
import com.lvpb.scorpio.framework.expression.execute.FormulaErrorType;
import com.lvpb.scorpio.framework.expression.graph.FormulaSetAssembler;
import com.lvpb.scorpio.framework.expression.service.ExpressionService;
import com.lvpb.scorpio.framework.expression.service.FormExpressionFacade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExpressionContractTest {

    private ScorpioExpressionProperties properties;
    private SandboxedAviatorEngine engine;
    private ExpressionValidator validator;
    private CompileCache cache;
    private VariableScope scope;

    @BeforeEach
    void setUp() {
        properties = new ScorpioExpressionProperties();
        engine = new SandboxedAviatorEngine(properties);
        BuiltinFunctions.registerAll(engine);
        validator = new ExpressionValidator(properties, builtinCodes());
        cache = new CompileCache(properties);
        scope = VariableScope.of(
                ExpressionVariable.of("amount"),
                ExpressionVariable.of("rate"));
    }

    @Test
    void contextStartsWithExpressionBeans() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ScorpioExpressionAutoConfiguration.class))
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(ExpressionService.class);
                    assertThat(ctx).hasSingleBean(FormExpressionFacade.class);
                    assertThat(ctx).doesNotHaveBean("redisConnectionFactory");
                });
    }

    @Test
    void sandboxBlocksClassEscape() {
        assertThatThrownBy(() -> engine.execute(
                engine.compile("''.getClass().forName('java.lang.Runtime')"), new HashMap<>()))
                .isInstanceOf(FrameworkException.class);
    }

    @Test
    void timeoutUsesExpressionReason() {
        properties.setTimeout(Duration.ofMillis(200));
        properties.setMaxLoopCount(1_000_000_000);
        SandboxedAviatorEngine slow = new SandboxedAviatorEngine(properties);
        assertThatThrownBy(() -> slow.execute(
                slow.compile("a = 0; for i in range(0, 100000000) { a = a + 1 }"),
                new HashMap<>()))
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_TIMEOUT);
    }

    @Test
    void unknownVariableRejected() {
        ExpressionService service = new ExpressionService(engine, validator, cache, properties, 1L);
        assertThatThrownBy(() -> service.evaluate("amout * 2", scope, new HashMap<>()))
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_UNKNOWN_VARIABLE);
    }

    @Test
    void nestingDepthEnforced() {
        properties.setMaxStackDepth(2);
        String deep = "((((1))))";
        assertThatThrownBy(() -> validator.validate(deep, Set.of(), scope))
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_DEPTH_EXCEEDED);
    }

    @Test
    void formFacadeLenientCascades() {
        FormulaSetAssembler assembler = new FormulaSetAssembler(engine, validator, cache, properties, 1L);
        FormExpressionFacade facade = new FormExpressionFacade(
                assembler, new FormulaExecutionEngine(engine, properties));
        Map<String, String> formulas = new LinkedHashMap<>();
        formulas.put("total", "amount * rate");
        formulas.put("grand", "total + 100");
        Map<String, Object> env = new HashMap<>();
        env.put("amount", "bad");
        env.put("rate", 2);
        var result = facade.evaluate("v1", scope, formulas,
                FormulaExecutionContext.of("order", "v1", env),
                FormulaExecutionEngine.Mode.LENIENT);
        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().getFirst().errorType()).isEqualTo(FormulaErrorType.EXECUTION_FAILED);
        assertThat(result.skipped()).hasSize(1);
        assertThat(result.skipped().getFirst().errorType()).isEqualTo(FormulaErrorType.UPSTREAM_FAILED);
    }

    @Test
    void formFacadeStrictAborts() {
        FormulaSetAssembler assembler = new FormulaSetAssembler(engine, validator, cache, properties, 1L);
        FormExpressionFacade facade = new FormExpressionFacade(
                assembler, new FormulaExecutionEngine(engine, properties));
        Map<String, String> formulas = new LinkedHashMap<>();
        formulas.put("total", "amount * rate");
        Map<String, Object> env = new HashMap<>();
        env.put("amount", "bad");
        assertThatThrownBy(() -> facade.evaluate("v1", scope, formulas,
                FormulaExecutionContext.of("order", "v1", env),
                FormulaExecutionEngine.Mode.STRICT))
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_STRICT_FAILED);
    }

    private Set<String> builtinCodes() {
        Set<String> codes = new java.util.HashSet<>();
        String[][] builtin = {
                {"math", "abs", "round", "floor", "ceil", "max", "min", "pow", "sqrt"},
                {"string", "length", "contains", "startsWith", "endsWith", "indexOf", "replace", "substring"},
                {"date", "now", "today", "diffDays", "addDays"},
                {"logic", "if", "coalesce", "isEmpty"},
                {"seq", "list", "set", "map"}
        };
        for (String[] group : builtin) {
            for (int i = 1; i < group.length; i++) {
                codes.add(group[0] + ":" + group[i]);
            }
        }
        return codes;
    }
}
