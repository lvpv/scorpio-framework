package com.lvpb.scorpio.framework.protection.idempotent;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.protection.annotation.Idempotent;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.aspectj.lang.ProceedingJoinPoint;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * STRICT 短窗防重策略
 *
 * <p><b>语义</b>：执行中互斥（RLock watchdog——方法多长锁多长）+ 成功后
 * {@code window} 秒执行标记（SETNX TTL）——<b>窗口从成功时刻起算</b>，窗口内
 * 重复请求查标记即拒 429。失败不写标记（失败允许立即重试）。</p>
 *
 * <p><b>fail 语义</b>：执行锁/标记是性能件——通道异常全并发放行
 * （fail-open，防护静默失效仅此请求）；底座缺席同穿透。业务异常原样上抛
 * （不标记不缓存）——通道异常与业务异常在代码结构上严格分离。</p>
 *
 * <p>支持重入（RLock 同线程）——同类内递归调用不再自锁。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Slf4j
public class StrictStrategyHandler implements IdempotentStrategyHandler {

    private final CacheClient cacheClient;
    private final @Nullable RedissonClient redisson;

    /**
     * 构造注入。
     *
     * @param cacheClient cache 门面（KV 直通——执行标记 SETNX/查询）
     * @param redisson     Redisson（可空——缺席穿透）
     * @param idempotent   注解实例（window/message）
     */
    public StrictStrategyHandler(CacheClient cacheClient, @Nullable RedissonClient redisson) {
        this.cacheClient = cacheClient;
        this.redisson = redisson;
    }

    /**
     * 短窗防重。窗口内已成功则拒绝；没有 Redis 或抢锁失败时放行执行。
     *
     * @param joinPoint 切点
     * @param idempotentKey 幂等键
     * @param idempotent 注解
     * @return 业务结果
     */
    @Override
    public Object handle(ProceedingJoinPoint joinPoint, String idempotentKey,
                                 Idempotent idempotent) throws Throwable {
        String markKey = markKey(idempotentKey);
        // 前置：窗口内已成功执行过——直接拒（不触碰锁）
        if (isMarked(markKey)) {
            throw rejected(idempotent);
        }
        if (Objects.isNull(redisson)) {
            // 底座缺席——穿透执行（STRICT 防重为 UX 件，不放行为正确性件语义）
            return joinPoint.proceed();
        }
        // 第一段：锁获取（通道异常 fail-open 全并发放行）
        RLock lock = redisson.getLock(lockKey(idempotentKey));
        boolean locked;
        try {
            // watchdog 纪律：tryLock(wait) 无 leaseTime——方法多长锁多长
            locked = lock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            // 中断位已恢复——线程被取消时不应执行业务（request cancel 场景），
            // 传播中断使上层终止请求而非继续业务（fail-open 的边界在通道故障，不含线程取消）
            throw e;
        } catch (Exception channelFailure) {
            return joinPoint.proceed();
        }
        // 第二段：持锁业务（竞争拒绝/业务异常均原样上抛——不吞不转译）
        try {
            if (!locked) {
                // 执行中并发——同窗口语义拒绝
                throw rejected(idempotent);
            }
            // double-check：持锁后复检标记（前持锁者可能刚写完）
            if (isMarked(markKey)) {
                throw rejected(idempotent);
            }
            Object result = joinPoint.proceed();
            // 第三段：成功写执行标记（标记通道失败静默——成功结果照常返回）
            markQuietly(markKey, idempotent);
            return result;
        } finally {
            unlockQuietly(locked, lock);
        }
    }

    private BusinessException rejected(Idempotent idempotent) {
        return new BusinessException(CoreExceptionCode.DUPLICATE_SUBMIT,
                idempotent.message(), null);
    }

    private boolean isMarked(String markKey) {
        try {
            return Objects.nonNull(cacheClient.get(markKey));
        } catch (Exception e) {
            // 标记通道异常——fail-open（视为无标记，防护失效仅此请求）
            return false;
        }
    }

    private void markQuietly(String markKey, Idempotent idempotent) {
        try {
            Duration window = org.springframework.boot.convert.DurationStyle
                    .detectAndParse(idempotent.window());
            cacheClient.setIfAbsent(markKey, "1", window);
        } catch (Exception e) {
            // 写标记失败不影响成功结果返回（fail-open 语义一致性——P2 修复：静默是缺陷，补 WARN 可观测）
            log.warn("[scorpio][protection] 幂等标记写入失败（fail-open）: {}", e.getMessage());
        }
    }

    private String markKey(String idempotentKey) {
        return ProtectionConstants.IDEMPOTENT_PREFIX + idempotentKey
                + ProtectionConstants.IDEMPOTENT_MARK_SUFFIX;
    }

    private String lockKey(String idempotentKey) {
        return ProtectionConstants.IDEMPOTENT_PREFIX + idempotentKey
                + ProtectionConstants.IDEMPOTENT_LOCK_SUFFIX;
    }

    private void unlockQuietly(boolean locked, RLock lock) {
        if (!locked) {
            return;
        }
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (Exception e) {
            // 解锁失败不阻塞（watchdog 超时自愈/连接断开自动过期——P2 修复：静默是缺陷，
            // unlock 失败后 watchdog 在线程存活期间持续续期可能形成长死锁，运维必须可见）
            log.warn("[scorpio][protection] 幂等锁解锁失败（watchdog 将超时自愈）: {}", e.getMessage());
        }
    }
}