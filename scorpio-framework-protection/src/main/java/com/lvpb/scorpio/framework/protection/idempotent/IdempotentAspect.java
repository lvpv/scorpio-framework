package com.lvpb.scorpio.framework.protection.idempotent;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.protection.annotation.Idempotent;
import com.lvpb.scorpio.framework.protection.key.ProtectionKeyResolver;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;

import java.lang.reflect.Method;
import java.util.Optional;

/**
 * 幂等切面（25 号 Q10——切面序 -100：限流(-200)之后）
 *
 * <p><b>流程</b>：注解解析 → key 解析（身份段缺失→穿透执行）→ 策略 Map 分发
 * → Handler 执行。</p>
 *
 * <p><b>fail-fast 纪律</b>（修 forge 坑：handler 缺失 warn 后放行）：策略
 * Map 构建期穷举校验——枚举无对应 Handler 即启动失败，防护静默失效零容忍。</p>
 *
 * <p><b>身份缺失穿透</b>（Q3 scope 档）：缺租户/用户 → 直接 proceed
 * （fail-safe：不防护不降级共享——降级共享=跨租户串台拦截）。</p>
 *
 * <p>Handler 为<b>每注解实例</b>构建（注解属性 window/message 等随实例走）——
 * 切面持实例级 Handler 缓存（同方法同注解复用，ConcurrentHashMap by
 * (method, annotation)）。</p>
 *
 * @author lvpb
 */
@Aspect
public class IdempotentAspect implements Ordered {

    private final ProtectionKeyResolver keyResolver;
    private final IdempotentStrategyHandlerFactory handlerFactory;

    /**
     * 构造注入。
     *
     * @param keyResolver     key 共享内核
     * @param handlerFactory  策略 Handler 工厂（域 Bean 组装——fail-fast 校验内聚）
     */
    public IdempotentAspect(ProtectionKeyResolver keyResolver,
                            IdempotentStrategyHandlerFactory handlerFactory) {
        this.keyResolver = keyResolver;
        this.handlerFactory = handlerFactory;
    }

    /**
     * 幂等拦截（方法级注解——Type 不在 Target 不承诺）。
     *
     * @param pjp         切点
     * @param idempotent  注解实例
     * @return 业务或回放结果
     */
    @Around("@annotation(idempotent)")
    public Object around(ProceedingJoinPoint pjp, Idempotent idempotent) throws Throwable {
        Method method = ProtectionKeyResolver.resolveMethod(pjp);
        Object[] args = pjp.getArgs();
        // 幂等键（身份段——缺失穿透：不防护不降级共享）
        Optional<String> idempotentKey = keyResolver.resolveIdempotent(
                idempotent.scope(), method, args, idempotent.key());
        if (idempotentKey.isEmpty()) {
            return pjp.proceed();
        }
        IdempotentStrategyHandler handler = handlerFactory.handler(idempotent.strategy());
        return handler.handle(pjp, idempotentKey.orElseThrow(), idempotent);
    }


    /**
     * 切面顺序（Q10 契约：限流最外 -200 → 幂等/锁 -100）。
     *
     * @return 顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }

}
