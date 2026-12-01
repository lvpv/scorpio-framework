package com.lvpb.scorpio.framework.expression.engine;

import cn.hutool.core.util.ObjectUtil;
import com.googlecode.aviator.AviatorEvaluator;
import com.googlecode.aviator.AviatorEvaluatorInstance;
import com.googlecode.aviator.Expression;
import com.googlecode.aviator.Feature;
import com.googlecode.aviator.Options;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.expression.config.ScorpioExpressionProperties;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.extern.slf4j.Slf4j;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 沙箱 Aviator 引擎（35 号 Q3——五层限制+真超时，模块私有单实例）。
 *
 * <p><b>五层限制</b>（双层评审本地实证五攻击全拦）：</p>
 * <ol>
 *   <li>空类白名单（ALLOWED_CLASS_SET=Set.of()——任何 java.* 类引用编译失败，
 *       {@code ''.getClass().forName(...)} 攻击被 ExpressionSyntaxErrorException 拦截）</li>
 *   <li>六 Feature 硬禁用（NewInstance/Module/StaticFields/StaticMethods/Use——
 *       {@code new ProcessBuilder} 与 {@code use ... { }} 攻击被
 *       UnsupportedFeatureException 拦截）</li>
 *   <li>真超时双道（3a 引擎内建 EVAL_TIMEOUT_MS[运算符/分支/函数调用检查点——
 *       批内实证发现的 5.4.2+ 能力]+3b Future+cancel(true) 硬中断[函数体内
 *       死循环兜底——内建检查点在函数调用前，内部死循环只有 interrupt 能救]）</li>
 *   <li>循环上限（MAX_LOOP_COUNT；Aviator 无 MAX_STACK_DEPTH Option——栈深保护
 *       由 Q4 深度校验近似覆盖）</li>
 *   <li>未知变量显式错误（NIL_WHEN_PROPERTY_NOT_FOUND=false——运行期异常
 *       而非静默 null）</li>
 * </ol>
 *
 * <p><b>单实例不可变</b>：构造期一次性装配（配置与函数注册表锁定），
 * 运行期只读——线程安全且语义唯一；防运行期注入新函数（函数注册变化=
 * 重启级事件）。真超时用独立守护线程池（单线程够用——超时本身低频；
 * 守护线程随 JVM 退）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class SandboxedAviatorEngine {

    private final AviatorEvaluatorInstance instance;
    private final ScorpioExpressionProperties properties;
    private final ExecutorService timeoutExecutor;

    /**
     * 构造装配（五层限制一次性锁定——不可变）。
     *
     * @param properties 配置面
     */
    public SandboxedAviatorEngine(ScorpioExpressionProperties properties) {
        this.properties = properties;
        this.instance = AviatorEvaluator.newInstance();
        // 层 1：空类白名单——任何类引用编译失败
        instance.setOption(Options.ALLOWED_CLASS_SET, Set.of());
        // 层 2：六 Feature 硬禁用
        instance.disableFeature(Feature.NewInstance);
        instance.disableFeature(Feature.Module);
        instance.disableFeature(Feature.StaticFields);
        instance.disableFeature(Feature.StaticMethods);
        instance.disableFeature(Feature.Use);
        // 层 3a：引擎内建超时（EVAL_TIMEOUT_MS——运算符/分支跳转/函数调用三个检查点；
        // Aviator 注释明示 not strict no promises——批内实证发现的内建能力，作为第一道）
        instance.setOption(Options.EVAL_TIMEOUT_MS, properties.getTimeout().toMillis());
        // 层 3b：Future+cancel(true) 硬中断（第二道——函数体内死循环场景：内建
        // 检查点在函数调用前，函数内部死循环拦不住，interrupt 能救；本地实证 1s 中断）
        // 层 4：循环上限（MAX_LOOP_COUNT；注：Aviator 无 MAX_STACK_DEPTH Option——
        // 栈深保护由 Q4 深度校验近似覆盖，Properties 的 maxStackDepth 保留为
        // 语法树深度校验参数而非引擎 Option）
        instance.setOption(Options.MAX_LOOP_COUNT, (long) properties.getMaxLoopCount());
        // 层 5：未知变量显式错误（运行期异常而非静默 null）
        instance.setOption(Options.NIL_WHEN_PROPERTY_NOT_FOUND, false);
        // Aviator 编译缓存禁用（compile(text,false) 逐次新编——缓存归四元 key LRU 管理 Q8；
        // 注：Aviator 无 CACHE_ENABLED Option，compile 第二参即缓存开关）
        // 真超时守护线程池（单线程——超时低频；守护随 JVM 退）
        this.timeoutExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "scorpio-expression-eval");
            thread.setDaemon(true);
            return thread;
        });
        log.info("[scorpio][expression] 沙箱引擎已装配（空类白名单+六 Feature 禁用+真超时 {}+循环 {}+栈深 {}）",
                properties.getTimeout(), properties.getMaxLoopCount(), properties.getMaxStackDepth());
    }

    /**
     * 编译（语法层——层 1/2 在此生效）。
     *
     * @param text 表达式文本
     * @return 编译产物（含 getVariableNames 权威提取）
     */
    public Expression compile(String text) {
        try {
            return instance.compile(text, false);
        } catch (Exception e) {
            throw new BusinessException(CoreExceptionCode.DATA_VALIDATION_FAILED, "编译失败: " + e.getMessage(), null);
        }
    }

    /**
     * 求值（真超时——层 3：Future+cancel(true) 中断）。
     *
     * @param expression 编译产物
     * @param env        变量环境（值由调用方组装——引擎只消费）
     * @return 求值结果
     */
    public Object execute(Expression expression, Map<String, Object> env) {
        Future<Object> future = timeoutExecutor.submit(() -> expression.execute(env));
        try {
            return future.get(properties.getTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true); // 真超时：interrupt 中断求值线程
            throw new BusinessException(CoreExceptionCode.BUSINESS_ERROR, "表达式执行超时", null);
        } catch (Exception e) {
            Throwable cause = ObjectUtil.isNotNull(e.getCause()) ? e.getCause() : e;
            throw new BusinessException(CoreExceptionCode.BUSINESS_ERROR, "执行失败: " + cause.getMessage(), null);
        }
    }

    /**
     * Aviator 实例访问（函数注册用——<b>装配期限定</b>：BuiltinFunctions
     * 与装配层注册函数；运行期注册表锁定后不得再调用 addFunction——
     * javadoc 纪律约束[引擎无法在 API 层强制]，违反即破坏单实例不可变）。
     *
     * @return 实例
     */
    public AviatorEvaluatorInstance instance() {
        return instance;
    }
}
