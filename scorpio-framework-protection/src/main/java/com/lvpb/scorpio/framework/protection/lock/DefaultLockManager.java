package com.lvpb.scorpio.framework.protection.lock;

import org.jspecify.annotations.Nullable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 锁门面默认实现（Redisson watchdog / 本地降级双通道）
 *
 * <p><b>watchdog 纪律</b>：{@code tryLock(waitTime, unit)} <b>不带
 * leaseTime</b>——Redisson watchdog 自动续期（锁随持锁线程存活——方法多长
 * 锁多长）；unlock 即释放。挂死风险由切面慢锁告警（30s WARN）兜底。</p>
 *
 * <p><b>本地降级</b>：Redisson 缺席 → {@code ConcurrentHashMap<String,
 * ReentrantLock>}——单实例互斥语义完整闭合（同 JVM 天然串行）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class DefaultLockManager implements LockManager {

    private final @Nullable RedissonClient redisson;
    private final ConcurrentHashMap<String, ReentrantLock> localLocks = new ConcurrentHashMap<>();

    /**
     * 构造注入。
     *
     * @param redisson Redisson（可空——缺席降级本地锁）
     */
    public DefaultLockManager(@Nullable RedissonClient redisson) {
        this.redisson = redisson;
    }

    /**
     * 在等待时间内获取锁。没有 Redis 时用进程内锁。不设置租约，由看门狗续期。
     *
     * @param key 锁键
     * @param waitTime 最长等待
     * @return 是否拿到锁
     */
    @Override
    public boolean tryLock(String key, Duration waitTime) {
        if (Objects.isNull(redisson)) {
            // 没有 Redis 时按等待时间做有界等待，超时返回 false。
            if (Objects.isNull(waitTime) || waitTime.isNegative() || waitTime.isZero()) {
                return localLock(key).tryLock();
            }
            try {
                return localLock(key).tryLock(waitTime.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        try {
            // watchdog 纪律：tryLock(wait, unit) 不带 leaseTime——自动续期
            RLock lock = redisson.getLock(key);
            return lock.tryLock(waitTime.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * 释放当前线程持有的锁。
     *
     * @param key 锁键
     */
    @Override
    public void unlock(String key) {
        if (Objects.isNull(redisson)) {
            ReentrantLock local = localLocks.get(key);
            if (Objects.nonNull(local) && local.isHeldByCurrentThread()) {
                local.unlock();
                // 无人等待时移除本地锁，避免键一直留在表里。
                if (!local.hasQueuedThreads()) {
                    localLocks.remove(key, local);
                }
            }
            return;
        }
        try {
            RLock lock = redisson.getLock(key);
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (Exception e) {
            // 解锁失败不阻塞（watchdog 超时自愈/连接断开自动过期）
        }
    }

    private ReentrantLock localLock(String key) {
        return localLocks.computeIfAbsent(key, k -> new ReentrantLock());
    }
}