package com.lvpb.scorpio.framework.outbound.resilience;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.constant.OutboundConstants;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import com.lvpb.scorpio.framework.protection.circuitbreaker.CircuitBreakerManager;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RSemaphore;
import org.redisson.api.RedissonClient;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Semaphore;

/**
 * 出站韧性护栏。bulkhead 按场景；熔断管理器缺席时该段直接放行。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class OutboundResilienceGuard {

    private final @Nullable Object redisson;
    private final @Nullable Object circuitBreakerManager;
    private final int maxConcurrent;
    private final ConcurrentMap<String, Semaphore> localBulkhead = new ConcurrentHashMap<>();

    /**
     * @param redisson Redisson，可空（本地信号量）
     * @param circuitBreakerManager 熔断，可空（不熔断）
     * @param maxConcurrent        场景并发上限
     */
    public OutboundResilienceGuard(@Nullable Object redisson,
                                   @Nullable Object circuitBreakerManager,
                                   int maxConcurrent) {
        this.redisson = redisson;
        this.circuitBreakerManager = circuitBreakerManager;
        this.maxConcurrent = maxConcurrent;
    }

    /**
     * 进闸。
     *
     * @param scene 场景
     */
    public void acquire(String scene) {
        if (!tryAcquireBulkhead(scene)) {
            throw new FrameworkException(OutboundReason.OUTBOUND_BULKHEAD_FULL);
        }
        CircuitBreakerManager breaker = circuitBreaker();
        if (Objects.nonNull(breaker)
                && !breaker.tryAcquire(OutboundConstants.CIRCUIT_BREAKER_KEY_PREFIX + scene)) {
            release(scene);
            throw new FrameworkException(OutboundReason.OUTBOUND_CIRCUIT_OPEN);
        }
    }

    /**
     * 记成功。熔断缺席时无操作。
     *
     * @param scene 场景
     */
    public void recordSuccess(String scene) {
        CircuitBreakerManager breaker = circuitBreaker();
        if (Objects.nonNull(breaker)) {
            breaker.recordSuccess(OutboundConstants.CIRCUIT_BREAKER_KEY_PREFIX + scene);
        }
    }

    /**
     * 记失败。熔断缺席时无操作。
     *
     * @param scene 场景
     */
    public void recordFailure(String scene) {
        CircuitBreakerManager breaker = circuitBreaker();
        if (Objects.nonNull(breaker)) {
            breaker.recordFailure(OutboundConstants.CIRCUIT_BREAKER_KEY_PREFIX + scene);
        }
    }

    /**
     * 出闸。调用方在 finally 中调用。
     *
     * @param scene 场景
     */
    public void release(String scene) {
        if (Objects.isNull(redisson)) {
            Semaphore local = localBulkhead.get(scene);
            if (Objects.nonNull(local)) {
                local.release();
            }
            return;
        }
        redissonClient().getSemaphore(OutboundConstants.BULKHEAD_KEY_PREFIX + scene).release();
    }

    private boolean tryAcquireBulkhead(String scene) {
        if (Objects.isNull(redisson)) {
            Semaphore local = localBulkhead.computeIfAbsent(scene, key -> new Semaphore(maxConcurrent));
            return local.tryAcquire();
        }
        RSemaphore semaphore = redissonClient().getSemaphore(OutboundConstants.BULKHEAD_KEY_PREFIX + scene);
        if (!semaphore.isExists()) {
            semaphore.trySetPermits(maxConcurrent);
        }
        return semaphore.tryAcquire();
    }

    private @Nullable RedissonClient redissonClient() {
        return (RedissonClient) redisson;
    }

    private @Nullable CircuitBreakerManager circuitBreaker() {
        return Objects.isNull(circuitBreakerManager) ? null : (CircuitBreakerManager) circuitBreakerManager;
    }
}
