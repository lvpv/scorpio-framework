package com.lvpb.scorpio.framework.cache.aop;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheable;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheConfig;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheEvict;
import com.lvpb.scorpio.framework.cache.annotation.ScorpioCachePut;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinitionResolver;
import com.lvpb.scorpio.framework.cache.definition.CacheRegistry;
import com.lvpb.scorpio.framework.cache.identity.CacheIdentity;
import com.lvpb.scorpio.framework.cache.identity.CacheIdentityProvider;
import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.cache.key.CacheKeyResolver;
import com.lvpb.scorpio.framework.cache.lock.SingleFlight;
import com.lvpb.scorpio.framework.cache.store.CacheLookup;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.Ordered;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 受管缓存切面（24 号 Q1/Q5——注解通道的拦截内核）
 *
 * <p><b>拦截形态</b>：单 @Around 三注解或表达式——@Repeatable（Evict 多缓存失效）
 * 下 {@code @annotation} 绑定不可靠，统一经 {@link AnnotatedElementUtils} 取全部
 * 声明、proceed 一次逐注解处理（免疫重复执行坑）。</p>
 *
 * <p><b>切面顺序契约</b>：{@code Ordered.LOWEST_PRECEDENCE - 100}（24 号 Q5 固定
 * 契约——事务切面外层，proceed 返回时事务通常已提交，afterCommit 双保险）。</p>
 *
 * <p><b>执行语义</b>：身份缺失穿透（计数）/ condition 空过 / unless 不回填 /
 * sync 单飞（watchdog 纪律）/ 写失效 afterCommit / 全链 fail-open 计数。</p>
 *
 * <p><b>定义注册双入口</b>：切面首次触发幂等注册（运行期兜底）+ 装配启动期全量
 * 预注册（管理端可见）——forge 同款双保险。</p>
 *
 * <p><b>事务与单飞交互注记</b>：回填经 afterCommit 延迟——长事务内等待者轮询窗
 * 读不到未提交回填将直穿（单飞收益在事务内降级，行为正确性不受损）。</p>
 *
 * @author lvpb
 */
@Aspect
public class ScorpioCacheAspect implements Ordered {

    private final CacheRegistry registry;
    private final CacheIdentityProvider identityProvider;
    private final CacheKeyResolver keyResolver;
    private final SingleFlight singleFlight;
    private final String appCode;
    private final CacheDefinitionResolver definitionResolver;
    private final ExpressionParser spelParser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    /**
     * 构造注入。
     *
     * @param registry         注册表枢纽
     * @param identityProvider 身份 SPI
     * @param keyResolver      key 解析器
     * @param singleFlight     击穿互斥
     * @param appCode          应用编码（锁键结构前缀——与 Registry 结构名同源）
     */
    public ScorpioCacheAspect(CacheRegistry registry, CacheIdentityProvider identityProvider,
                              CacheKeyResolver keyResolver, SingleFlight singleFlight,
                              CacheDefinitionResolver definitionResolver, String appCode) {
        this.registry = registry;
        this.identityProvider = identityProvider;
        this.keyResolver = keyResolver;
        this.singleFlight = singleFlight;
        this.definitionResolver = definitionResolver;
        this.appCode = appCode;
    }

    /**
     * 三注解统一拦截（或表达式——Repeatable 安全，proceed 一次）。
     *
     * @param pjp 切点
     * @return 方法结果
     */
    @Around("@annotation(com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheable)"
            + " || @annotation(com.lvpb.scorpio.framework.cache.annotation.ScorpioCachePut)"
            + " || @annotation(com.lvpb.scorpio.framework.cache.annotation.ScorpioCacheEvict)")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        Method method = resolveMethod(pjp);
        Object[] args = pjp.getArgs();
        Class<?> targetClass = ObjectUtil.isNotNull(pjp.getTarget())
                ? pjp.getTarget().getClass()
                : method.getDeclaringClass();

        Set<ScorpioCacheable> cacheables = AnnotatedElementUtils.findAllMergedAnnotations(
                method, ScorpioCacheable.class);
        Set<ScorpioCachePut> puts = AnnotatedElementUtils.findAllMergedAnnotations(
                method, ScorpioCachePut.class);
        Set<ScorpioCacheEvict> evicts = AnnotatedElementUtils.findAllMergedAnnotations(
                method, ScorpioCacheEvict.class);

        // 41 号遗留⑥（三B-P2）：混注解静默忽略——@ScorpioCacheable 与
        // @ScorpioCachePut/@ScorpioCacheEvict 混用时原实现只走 Cacheable 分支，
        // Put/Evict 被静默丢弃（业务以为失效了实际没失效——脏读）。混用
        // 抛出明确异常（开发期即暴露，优于运行期静默数据不一致）。
        if (!cacheables.isEmpty()) {
            if (!puts.isEmpty() || !evicts.isEmpty()) {
                throw new IllegalStateException("缓存注解混用：@ScorpioCacheable 不能与 "
                        + "@ScorpioCachePut/@ScorpioCacheEvict 同时标注于同一方法（"
                        + targetClass.getName() + "#" + method.getName()
                        + "）——语义冲突（读缓存与写/失效并存），请拆分方法");
            }
            return aroundCacheable(pjp, cacheables.iterator().next(), method, args, targetClass);
        }
        Object result = pjp.proceed();
        for (ScorpioCachePut put : puts) {
            handlePut(put, method, args, targetClass, result);
        }
        for (ScorpioCacheEvict evict : evicts) {
            handleEvict(evict, method, args, targetClass);
        }
        return result;
    }

    private Object aroundCacheable(ProceedingJoinPoint pjp, ScorpioCacheable annotation,
                                   Method method, Object[] args, Class<?> targetClass) throws Throwable {
        CacheDefinition definition = definitionResolver.resolve(method, targetClass,
                annotation.cacheName(), annotation.scope(), annotation.sync());
        CacheRegistry.CacheRuntime runtime = registry.register(definition);

        // condition 前置（false 不进缓存体系直接执行）
        if (StrUtil.isNotBlank(annotation.condition())
                && !evaluateSpel(annotation.condition(), method, args, null)) {
            return pjp.proceed();
        }
        CacheIdentity identity = identityProvider.resolve();
        Optional<String> logicalKey = keyResolver.resolve(definition, identity, method, args, annotation.key());
        if (logicalKey.isEmpty()) {
            // 身份缺失穿透（Q4——宁可不缓存不可串数据）
            runtime.recordIdentityPenetration();
            return pjp.proceed();
        }
        String entryKey = logicalKey.orElseThrow();
        CacheLookup lookup = safeLookup(runtime, entryKey);
        if (lookup.hit()) {
            runtime.recordHit();
            return lookup.value();
        }
        runtime.recordLoaderMiss();
        if (!definition.sync()) {
            // 关单飞——直跑回填（unless 后置判定）
            Object result = pjp.proceed();
            writeBackIfAllowed(runtime, annotation, method, args, entryKey, result);
            return result;
        }
        String lockKey = keyResolver.lockKey(structurePrefix(definition.name()), entryKey);
        return singleFlight.execute(lockKey,
                () -> safeLookup(runtime, entryKey),
                () -> {
                    try {
                        return pjp.proceed();
                    } catch (RuntimeException e) {
                        throw e;
                    } catch (Throwable e) {
                        throw new RuntimeException(e);
                    }
                },
                result -> writeBackIfAllowed(runtime, annotation, method, args, entryKey, result));
    }

    private void handlePut(ScorpioCachePut annotation, Method method, Object[] args,
                           Class<?> targetClass, @Nullable Object result) {
        CacheDefinition definition = definitionResolver.resolve(method, targetClass,
                annotation.cacheName(), null, null);
        CacheRegistry.CacheRuntime runtime = registry.register(definition);
        if (StrUtil.isNotBlank(annotation.condition())
                && !evaluateSpel(annotation.condition(), method, args, null)) {
            return;
        }
        if (StrUtil.isNotBlank(annotation.unless())
                && evaluateSpel(annotation.unless(), method, args, result)) {
            return;
        }
        CacheIdentity identity = identityProvider.resolve();
        Optional<String> logicalKey = keyResolver.resolve(definition, identity, method, args, annotation.key());
        if (logicalKey.isEmpty()) {
            runtime.recordIdentityPenetration();
            return;
        }
        String entryKey = logicalKey.orElseThrow();
        boolean nullValue = ObjectUtil.isNull(result);
        if (nullValue && !definition.cacheNull()) {
            return;
        }
        CacheTransactionExecutor.afterCommit(() -> {
            runtime.store().put(entryKey, result, nullValue);
            runtime.recordPut();
        }, runtime::recordFailure);
    }

    private void handleEvict(ScorpioCacheEvict annotation, Method method, Object[] args,
                             Class<?> targetClass) {
        if (!annotation.allEntries() && StrUtil.isBlank(annotation.key())) {
            // 非法组合（无 key 且未 allEntries）——no-op（宽容语义，拼写错误由类声明校验兜底）
            return;
        }
        CacheDefinition definition = definitionResolver.resolve(method, targetClass,
                annotation.cacheName(), null, null);
        CacheRegistry.CacheRuntime runtime = registry.register(definition);
        if (annotation.allEntries()) {
            CacheTransactionExecutor.afterCommit(() -> {
                runtime.store().clear();
                runtime.recordEviction();
            }, runtime::recordFailure);
            return;
        }
        CacheIdentity identity = identityProvider.resolve();
        Optional<String> logicalKey = keyResolver.resolve(definition, identity, method, args, annotation.key());
        CacheTransactionExecutor.afterCommit(() -> logicalKey.ifPresent(entryKey -> {
            runtime.store().evict(entryKey);
            runtime.recordEviction();
        }), runtime::recordFailure);
    }

    private boolean evaluateSpel(String spel, Method method, Object[] args, @Nullable Object result) {
        try {
            Object[] safeArgs = ObjectUtil.isNull(args) ? new Object[0] : args;
            StandardEvaluationContext context = new MethodBasedEvaluationContext(
                    null, method, safeArgs, parameterNameDiscoverer);
            if (ObjectUtil.isNotNull(result)) {
                context.setVariable("result", result);
            }
            Expression expression = spelParser.parseExpression(spel);
            return Boolean.TRUE.equals(expression.getValue(context, Boolean.class));
        } catch (Exception e) {
            // fail-open（批 8 评审）：SpEL 求值异常按保守方向处理——condition→false（不进缓存
            // 直接执行）、unless→false（照常回填）——缓存设施异常不阻塞业务（宪法）
            return false;
        }
    }

    private void writeBackIfAllowed(CacheRegistry.CacheRuntime runtime, ScorpioCacheable annotation,
                                    Method method, Object[] args, String entryKey, @Nullable Object result) {
        if (StrUtil.isNotBlank(annotation.unless())
                && evaluateSpel(annotation.unless(), method, args, result)) {
            return;
        }
        boolean nullValue = ObjectUtil.isNull(result);
        if (nullValue && !runtime.definition().cacheNull()) {
            return;
        }
        CacheTransactionExecutor.afterCommit(() -> {
            runtime.store().put(entryKey, result, nullValue);
            runtime.recordPut();
        }, runtime::recordFailure);
    }

    private CacheLookup safeLookup(CacheRegistry.CacheRuntime runtime, String entryKey) {
        try {
            return runtime.lookup(entryKey);
        } catch (Exception e) {
            // 读取失败 fail-open 穿透 + 计数（不阻塞业务）
            runtime.recordFailure();
            return CacheLookup.miss();
        }
    }

    private String structurePrefix(String cacheName) {
        return "scorpio:" + appCode + ":" + cacheName;
    }

    private Method resolveMethod(ProceedingJoinPoint pjp) {
        Method declared = ((MethodSignature) pjp.getSignature()).getMethod();
        Class<?> target = ObjectUtil.isNotNull(pjp.getTarget())
                ? pjp.getTarget().getClass()
                : declared.getDeclaringClass();
        return AopUtils.getMostSpecificMethod(declared, target);
    }

    /**
     * 切面顺序（24 号 Q5 固定契约——事务切面外层）。
     *
     * @return 顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }
}
