package com.lvpb.scorpio.framework.test.expression;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.expression.compile.CompileCache;
import com.lvpb.scorpio.framework.expression.compile.ExpressionValidator;
import com.lvpb.scorpio.framework.expression.compile.VariableScope;
import com.lvpb.scorpio.framework.expression.compile.ExpressionVariable;
import com.lvpb.scorpio.framework.expression.ast.AstNode;
import com.lvpb.scorpio.framework.expression.ast.AstToJsonCodec;
import com.lvpb.scorpio.framework.expression.compile.AstToAviatorCompiler;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.expression.engine.BuiltinFunctions;
import com.lvpb.scorpio.framework.expression.engine.SandboxedAviatorEngine;
import com.lvpb.scorpio.framework.expression.exception.ExpressionReason;
import com.lvpb.scorpio.framework.expression.execute.FieldError;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionContext;
import com.lvpb.scorpio.framework.expression.execute.FormulaErrorType;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionEngine;
import com.lvpb.scorpio.framework.expression.execute.FormulaExecutionResult;
import com.lvpb.scorpio.framework.expression.execute.FormulaSet;
import com.lvpb.scorpio.framework.expression.graph.FormulaSetAssembler;
import com.lvpb.scorpio.framework.expression.service.ExpressionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * expression 单元测试（35 号验收——沙箱逃逸攻击集/三重校验/AST 协议回环/
 * DAG 环检测与深度/STRICT-LENIENT 双模式/级联跳过/超时/四元 key 缓存/
 * 内置函数/LIST<ENUM>占位）。
 *
 * @author lvpb
 */
class ExpressionUnitTests {

    private ScorpioExpressionProperties properties;
    private SandboxedAviatorEngine engine;
    private ExpressionValidator validator;
    private CompileCache cache;
    private VariableScope orderScope;

    @BeforeEach
    void setup() {
        properties = new ScorpioExpressionProperties();
        engine = new SandboxedAviatorEngine(properties);
        BuiltinFunctions.registerAll(engine);
        Set<String> functions = builtinCodes();
        validator = new ExpressionValidator(properties, functions);
        cache = new CompileCache(properties);
        orderScope = VariableScope.of(
                ExpressionVariable.of("amount", ExpressionVariable.ValueType.NUMBER),
                ExpressionVariable.of("rate", ExpressionVariable.ValueType.NUMBER),
                ExpressionVariable.of("qty", ExpressionVariable.ValueType.NUMBER),
                ExpressionVariable.of("status", ExpressionVariable.ValueType.STRING));
    }

    @AfterEach
    void clean() {
        // 引擎守护线程随 JVM 退（daemon）——无需显式清理
    }

    // ==================== 沙箱逃逸攻击集（Q3——五攻击+变体） ====================

    @Test
    void sandboxEscapeAttacksAllBlocked() {
        String[] attacks = {
                "''.getClass().forName('java.lang.Runtime')",
                "new java.lang.ProcessBuilder('id')",
                "System.currentTimeMillis()",
                "Math.abs(-1)",
                "use java.util.HashMap { HashMap.new() }",
                "java.lang.Runtime",
                "getClass()",
        };
        for (String attack : attacks) {
            assertThatThrownBy(() -> engine.execute(engine.compile(attack), new HashMap<>()))
                    .as("攻击被拦截: " + attack)
                    .isInstanceOf(Exception.class);
        }
        // 正常公式不受影响
        Map<String, Object> env = new HashMap<>();
        env.put("amount", 1500);
        assertThat(engine.execute(engine.compile("amount > 1000 ? '大单' : '小单'"), env))
                .isEqualTo("大单");
    }

    @Test
    void timeoutInterruptsInfiniteLoop() {
        properties.setTimeout(Duration.ofMillis(300));
        properties.setMaxLoopCount(1_000_000_000);  // 循环上限放开——让超时先命中
        SandboxedAviatorEngine timeoutEngine = new SandboxedAviatorEngine(properties);
        // for 大循环（MAX_LOOP_COUNT 路径会被循环上限拦截——这里测超时通道：
        // 循环上限故意放大，让 EVAL_TIMEOUT_MS/Future 真超时先命中）
        assertThatThrownBy(() -> timeoutEngine.execute(
                timeoutEngine.compile("a = 0; for i in range(0, 100000000) { a = a + 1 }"),
                new HashMap<>()))
                .as("大循环被超时中断（真超时双道之一先命中）")
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_TIMEOUT);
    }

    // ==================== 三重校验（Q4） ====================

    @Test
    void unknownVariableRejectedAtCompile() {
        ExpressionService service = new ExpressionService(engine, validator, cache, properties, 1L);
        assertThatThrownBy(() -> service.evaluate("amout * 2", orderScope, new HashMap<>()))
                .as("拼写错误 amout 编译期拦截")
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_UNKNOWN_VARIABLE);
    }

    @Test
    void unknownFunctionRejected() {
        // unknownNs.fn 不在已知 namespace——正则提取不产生 token；
        // math.unknown 在已知 namespace 但不在注册表
        assertThatThrownBy(() -> validator.validate("math.unknown(1)",
                Set.of(), orderScope))
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_UNKNOWN_FUNCTION);
    }

    @Test
    void lengthLimitEnforced() {
        properties.setMaxLength(10);
        assertThatThrownBy(() -> validator.validate("123456789012345",
                Set.of(), orderScope))
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_INVALID);
    }

    // ==================== AST 协议回环（Q2） ====================

    @Test
    void astRoundTripAndCompile() {
        // AST 构建：amount > 1000 ? '大单' : '小单'
        AstNode ast = new AstNode.Conditional(
                new AstNode.Binary(">", new AstNode.FieldRef("amount"), new AstNode.Literal(1000)),
                new AstNode.Literal("大单"),
                new AstNode.Literal("小单"));
        // 序列化回环
        String json = AstToJsonCodec.encode(ast).toString();
        String properJson = ast.toJson();
        AstNode decoded = AstNode.fromJson(properJson);
        String text = AstToAviatorCompiler.compile(decoded);
        // 求值
        ExpressionService service = new ExpressionService(engine, validator, cache, properties, 1L);
        Map<String, Object> env = new HashMap<>();
        env.put("amount", 1500);
        assertThat(service.evaluate(ast, orderScope, env)).isEqualTo("大单");
        env.put("amount", 500);
        assertThat(service.evaluate(ast, orderScope, env)).isEqualTo("小单");
        assertThat(text).contains("?");
    }

    // ==================== DAG 环检测与深度（Q8） ====================

    @Test
    void cycleDependencyRejectedAtAssembly() {
        FormulaSetAssembler assembler = new FormulaSetAssembler(engine, validator, cache, properties, 1L);
        Map<String, String> formulas = new LinkedHashMap<>();
        formulas.put("a", "b + 1");
        formulas.put("b", "a + 1");
        assertThatThrownBy(() -> assembler.assemble("v1", scopeOf("a", "b"), formulas))
                .as("循环依赖组装期拦截")
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_CYCLE);
    }

    @Test
    void depthLimitFailClosed() {
        FormulaSetAssembler assembler = new FormulaSetAssembler(engine, validator, cache, properties, 1L);
        properties.setMaxDependencyDepth(2);
        Map<String, String> formulas = new LinkedHashMap<>();
        formulas.put("f1", "1 + 1");
        formulas.put("f2", "f1 + 1");
        formulas.put("f3", "f2 + 1");   // 深度 3 超限 2
        assertThatThrownBy(() -> assembler.assemble("v1", scopeOf("f1", "f2", "f3"), formulas))
                .as("深度超限 fail-closed")
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_DEPTH_EXCEEDED);
    }

    @Test
    void topologicalOrderCorrect() {
        FormulaSetAssembler assembler = new FormulaSetAssembler(engine, validator, cache, properties, 1L);
        Map<String, String> formulas = new LinkedHashMap<>();
        formulas.put("total", "amount * rate");        // 依赖 amount/rate
        formulas.put("grand", "total + 100");          // 依赖 total
        FormulaSet set = assembler.assemble("v1", orderScope, formulas);
        assertThat(set.topologicalOrder()).as("依赖在前").containsExactly("total", "grand");
    }

    // ==================== 执行双模式（Q6） ====================

    @Test
    void strictModeAbortsOnFailure() {
        FormulaSet set = assembleChain();
        FormulaExecutionEngine executionEngine = new FormulaExecutionEngine(engine, properties);
        Map<String, Object> env = new HashMap<>();
        env.put("amount", "not-a-number");  // 类型错 → EXECUTION_FAILED
        FormulaExecutionContext context = FormulaExecutionContext.of("order", "v1", env);
        assertThatThrownBy(() -> executionEngine.execute(set, context,
                FormulaExecutionEngine.Mode.STRICT))
                .as("STRICT 任一失败中止")
                .isInstanceOf(FrameworkException.class)
                .extracting(e -> ((FrameworkException) e).getReason())
                .isEqualTo(ExpressionReason.EXPR_STRICT_FAILED);
    }

    @Test
    void lenientModeContinuesWithCascadeSkip() {
        FormulaSet set = assembleChain();
        FormulaExecutionEngine executionEngine = new FormulaExecutionEngine(engine, properties);
        Map<String, Object> env = new HashMap<>();
        env.put("amount", "not-a-number");
        FormulaExecutionContext context = FormulaExecutionContext.of("order", "v1", env);
        FormulaExecutionResult result = executionEngine.execute(set, context,
                FormulaExecutionEngine.Mode.LENIENT);
        assertThat(result.errors()).as("失败一条").hasSize(1);
        assertThat(result.errors().getFirst().errorType()).isEqualTo(FormulaErrorType.EXECUTION_FAILED);
        assertThat(result.skipped()).as("级联跳过一条").hasSize(1);
        assertThat(result.skipped().getFirst().errorType()).isEqualTo(FormulaErrorType.UPSTREAM_FAILED);
        assertThat(result.skipped().getFirst().failedUpstream()).as("根因指认").isEqualTo("total");
        assertThat(result.computedValues()).as("永不静默 null——无值不算成功").doesNotContainKey("total");
        // 出错字段旧值保持：target 不写回（env 里原值不动）
        assertThat(env.get("amount")).isEqualTo("not-a-number");
    }

    @Test
    void normalExecutionChain() {
        FormulaSet set = assembleChain();
        FormulaExecutionEngine executionEngine = new FormulaExecutionEngine(engine, properties);
        Map<String, Object> env = new HashMap<>();
        env.put("amount", 100);
        env.put("rate", 2);
        FormulaExecutionContext context = FormulaExecutionContext.of("order", "v1", env);
        FormulaExecutionResult result = executionEngine.execute(set, context,
                FormulaExecutionEngine.Mode.STRICT);
        assertThat(result.allSucceeded()).isTrue();
        assertThat(result.computedValues().get("total")).isEqualTo(200L);
        assertThat(result.computedValues().get("grand")).isEqualTo(300L);
    }

    // ==================== 内置函数（Q5） ====================

    @Test
    void builtinFunctionsWork() {
        Map<String, Object> env = new HashMap<>();
        env.put("x", -5);
        assertThat(engine.execute(engine.compile("math.abs(x)"), env)).isEqualTo(5L);
        assertThat(engine.execute(engine.compile("math.max(x, 3)"), env)).isEqualTo(3L);
        assertThat(engine.execute(engine.compile("string.length('scorpio')"), env)).isEqualTo(7L);
        assertThat(engine.execute(engine.compile("logic.coalesce(nil, 'fallback')"), env))
                .isEqualTo("fallback");
        assertThat(engine.execute(engine.compile("date.diffDays('2026-01-01', '2026-01-31')"), env))
                .isEqualTo(30L);
    }

    // ==================== 四元 key 缓存（Q8） ====================

    @Test
    void compileCacheFourPartKey() {
        ExpressionService service = new ExpressionService(engine, validator, cache, properties, 1L);
        VariableScope scopeA = VariableScope.of(ExpressionVariable.of("amount"));
        VariableScope scopeB = VariableScope.of(ExpressionVariable.of("amount"),
                ExpressionVariable.of("extra"));
        Map<String, Object> env = new HashMap<>();
        env.put("amount", 1);
        service.evaluate("amount + 1", scopeA, env);
        service.evaluate("amount + 1", scopeA, env);  // 命中
        // 不同白名单 → 不同 key → 不误命中（重新校验通过——extra 白名单不影响本表达式合法性）
        service.evaluate("amount + 1", scopeB, env);
        assertThat(cache.stats()).contains("hits=1").contains("misses=2");
    }

    // ==================== 工具 ====================

    private FormulaSet assembleChain() {
        FormulaSetAssembler assembler = new FormulaSetAssembler(engine, validator, cache, properties, 1L);
        Map<String, String> formulas = new LinkedHashMap<>();
        formulas.put("total", "amount * rate");
        formulas.put("grand", "total + 100");
        return assembler.assemble("v1", orderScope, formulas);
    }

    private VariableScope scopeOf(String... codes) {
        return VariableScope.of(java.util.Arrays.stream(codes)
                .map(ExpressionVariable::of).toList());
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
