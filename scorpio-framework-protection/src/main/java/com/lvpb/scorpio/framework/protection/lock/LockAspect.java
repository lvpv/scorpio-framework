package com.lvpb.scorpio.framework.protection.lock;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.protection.annotation.Lock;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.protection.key.ProtectionKeyResolver;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;

import java.lang.reflect.Method;
import java.time.Duration;

/**
 * 业务互斥锁切面（25 号 Q7——watchdog 纪律 + 慢锁告警）
 *
 * <p><b>流程</b>：key 解析（共享内核）→ LockManager.tryLock（waitTime）→
 * 超时 409 → 执行 → finally unlock → 持有超阈值 WARN 慢锁告警。</p>
 *
 * <p><b>慢锁告警</b>（watchdog 挂死风险的缓解）：持有超 {@code SLOW_LOCK_THRESHOLD}
 * 秒打 WARN——运维可见死锁态但不阻断（宁挂锁不放行——业务互斥数据一致性优先）。</p>
 *
 * <p><b>切面序 -100</b>（Q10 契约：限流 -200 最外 → 幂等/锁 -100——同层，
 * 与幂等叠加时执行序按 Spring 内部同序随机/业务可显式调整）。</p>
 *
 * @author lvpb
 */
@Slf4j
@Aspect
public class LockAspect implements Ordered {

    /**
     * 慢锁告警阈值（秒——watchdog 防超时破洞但防不了挂死：死循环=锁永不释放，
     * WARN 让运维可见）
     */
    private static final long SLOW_LOCK_THRESHOLD_SECONDS = 30;

    private final LockManager lockManager;
    private final ProtectionKeyResolver keyResolver;

    /**
     * 构造注入。
     *
     * @param lockManager 锁门面
     * @param keyResolver key 共享内核
     */
    public LockAspect(LockManager lockManager, ProtectionKeyResolver keyResolver) {
        this.lockManager = lockManager;
        this.keyResolver = keyResolver;
    }

    /**
     * 互斥拦截（超时 409 / 慢锁 WARN）。
     *
     * @param pjp  切点
     * @param lock 注解实例
     * @return 业务结果
     */
    @Around("@annotation(lock)")
    public Object around(ProceedingJoinPoint pjp, Lock lock) throws Throwable {
        Method method = ProtectionKeyResolver.resolveMethod(pjp);
        String digest = keyResolver.resolve(method, pjp.getArgs(), lock.key());
        String lockKey = ProtectionConstants.LOCK_PREFIX + digest;
        Duration waitTime = org.springframework.boot.convert.DurationStyle
                .detectAndParse(lock.waitTime());
        if (!lockManager.tryLock(lockKey, waitTime)) {
            throw new BusinessException(CoreExceptionCode.RESOURCE_CONFLICT, lock.message(), null);
        }
        long startedAt = System.nanoTime();
        try {
            return pjp.proceed();
        } finally {
            long heldSeconds = (System.nanoTime() - startedAt) / 1_000_000_000;
            if (heldSeconds > SLOW_LOCK_THRESHOLD_SECONDS) {
                log.warn("[scorpio] 慢锁告警：{} 持有 {}s > {}s 阈值（疑似业务挂死——watchdog 持续续期中，请核查）",
                        method.toGenericString(), heldSeconds, SLOW_LOCK_THRESHOLD_SECONDS);
            }
            lockManager.unlock(lockKey);
        }
    }


    /**
     * 切面顺序（Q10 契约：-100 同幂等层）。
     *
     * @return 顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 100;
    }
}
