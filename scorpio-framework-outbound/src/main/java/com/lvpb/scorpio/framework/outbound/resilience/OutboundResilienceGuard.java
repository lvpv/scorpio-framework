package com.lvpb.scorpio.framework.outbound.resilience;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.outbound.constant.OutboundConstants;
import com.lvpb.scorpio.framework.protection.circuitbreaker.CircuitBreakerManager;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RSemaphore;
import org.redisson.api.RedissonClient;

/**
 * 出站韧性护栏（29 号 Q9——bulkhead 按 scene + 熔断按 scene，protection 复用）。
 *
 * <p><b>bulkhead</b>：按 scene 信号量并发上限（缺省 32）——保护自身线程池；
 * Redis 缺席降级本地 Semaphore（护栏底线仍有效）。</p>
 *
 * @author lvpb
 */
public class OutboundResilienceGuard {

    private final @Nullable RedissonClient redisson;
    private final CircuitBreakerManager circuitBreakerManager;
    private final int maxConcurrent;
    private final java.util.concurrent.ConcurrentMap<String, java.util.concurrent.Semaphore> localBulkhead =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 构造注入。
     *
     * @param redisson             Redisson（可空——bulkhead 降级本地）
     * @param circuitBreakerManager 熔断管理器（protection 复用）
     * @param maxConcurrent       按 scene 并发上限
     */
    public OutboundResilienceGuard(@Nullable RedissonClient redisson,
                                   CircuitBreakerManager circuitBreakerManager,
                                   int maxConcurrent) {
        this.redisson = redisson;
        this.circuitBreakerManager = circuitBreakerManager;
        this.maxConcurrent = maxConcurrent;
    }

    /**
     * 进闸（bulkhead + 熔断——任一拒绝即抛）。
     *
     * @param scene 出站场景
     * @throws BusinessException BULKHEAD_FULL / 熔断快速拒绝 IllegalStateException
     */
    public void acquire(String scene) {
        if (!tryAcquireBulkhead(scene)) {
            throw new BusinessException(CoreExceptionCode.TOO_MANY_REQUESTS);
        }
        if (!circuitBreakerManager.tryAcquire(OutboundConstants.CIRCUIT_BREAKER_KEY_PREFIX + scene)) {
            release(scene);
            throw new IllegalStateException("出站熔断中（scene: " + scene + "）——外部目标故障快速拒绝");
        }
    }

    /**
     * 记成功（熔断半开探测成功清计数）。
     *
     * @param scene 出站场景
     */
    public void recordSuccess(String scene) {
        circuitBreakerManager.recordSuccess(OutboundConstants.CIRCUIT_BREAKER_KEY_PREFIX + scene);
    }

    /**
     * 记失败（熔断计数——4xx 不进这里由调用方分类）。
     *
     * @param scene 出站场景
     */
    public void recordFailure(String scene) {
        circuitBreakerManager.recordFailure(OutboundConstants.CIRCUIT_BREAKER_KEY_PREFIX + scene);
    }

    /**
     * 出闸（bulkhead 释放——调用方 finally 必调；熔断计数不在本方法）。
     *
     * @param scene 出站场景
     */
    public void release(String scene) {
        if (ObjectUtil.isNull(redisson)) {
            java.util.concurrent.Semaphore local = localBulkhead.get(scene);
            if (ObjectUtil.isNotNull(local)) {
                local.release();
            }
            return;
        }
        redisson.getSemaphore(OutboundConstants.BULKHEAD_KEY_PREFIX + scene).release();
    }

    private boolean tryAcquireBulkhead(String scene) {
        if (ObjectUtil.isNull(redisson)) {
            java.util.concurrent.Semaphore local = localBulkhead.computeIfAbsent(scene,
                    key -> new java.util.concurrent.Semaphore(maxConcurrent));
            return local.tryAcquire();
        }
        RSemaphore semaphore = redisson.getSemaphore(OutboundConstants.BULKHEAD_KEY_PREFIX + scene);
        if (!semaphore.isExists()) {
            semaphore.trySetPermits(maxConcurrent);
        }
        return semaphore.tryAcquire();
    }
}
