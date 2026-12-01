package com.lvpb.scorpio.framework.cache.lock;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.cache.constant.CacheConstants;
import com.lvpb.scorpio.framework.cache.store.CacheLookup;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 击穿互斥单飞（24 号击穿互斥机制契约——Q1/Q3/Q5 裁决的机制实现）
 *
 * <p><b>锁通道</b>：Redisson 在场=per-key RLock（锁 key=物理 key+":lock"——跨实例
 * 互斥）；缺席=JVM 内 per-key ReentrantLock（单实例语义）。</p>
 *
 * <p><b>等待语义</b>（Spring sync 同款）：等待窗（默认 5s）内以 50ms 节奏轮询
 * 缓存——等待者可读到持锁者回填的值不重复执行 loader；抢到锁后 double-check
 * 二次读仍 miss 才执行 loader。</p>
 *
 * <p><b>锁租期纪律</b>：RLock 走 {@code tryLock(0, unit)} <b>不设 leaseTime——
 * watchdog 自动续期</b>（旧平台 leaseTime=30s 无看门狗致超时并发的反面用例，
 * 修复姿态即本条）；loader 完成/异常 finally 释放。</p>
 *
 * <p><b>fail-open</b>：等待超时=直穿执行 loader 不回填（互斥是性能优化不是正确性
 * 依赖，不阻塞业务）；锁通道异常=同超时语义全并发执行。</p>
 *
 * @author lvpb
 */
public class SingleFlight {

    private final @Nullable RedissonClient redisson;
    /**
     * 本地锁表（P1-23 修复：弱键——此前 ConcurrentHashMap 强持全部 lockKey，
     * per-entry 粒度键[结构名:逻辑key:lock]在高基数缓存[per-user 数据]下
     * 每个 miss key 泄漏一个锁条目；WeakHashMap 锁键无强引用时条目随 GC
     * 回收，持锁期间方法栈锁键引用保证存活——同步守卫下 get/put 原子）
     */
    private final Map<String, ReentrantLock> localLocks = new WeakHashMap<>();
    private final Object localLocksGuard = new Object();

    /**
     * 构造注入。
     *
     * @param redisson Redisson 客户端（可空——缺席用 JVM 本地锁）
     */
    public SingleFlight(@Nullable RedissonClient redisson) {
        this.redisson = redisson;
    }

    /**
     * 本地锁获取（同步双检——WeakHashMap 非 ConcurrentHashMap，需守卫下原子 get/put）。
     */
    private ReentrantLock acquireLocalLock(String lockKey) {
        synchronized (localLocksGuard) {
            ReentrantLock lock = localLocks.get(lockKey);
            if (ObjectUtil.isNull(lock)) {
                lock = new ReentrantLock();
                localLocks.put(lockKey, lock);
            }
            return lock;
        }
    }

    /**
     * 单飞执行：等待窗内轮询缓存 → 抢锁 double-check → loader → 回填。
     *
     * @param <T>       值类型
     * @param lockKey   锁键（物理 key + ":lock"——调用方拼完整段）
     * @param cacheRead 缓存读（轮询与 double-check 共用同一读通道）
     * @param loader    回源逻辑（仅抢到锁者执行）
     * @param cacheWrite 回填（持锁者执行 loader 后写）
     * @return 值（缓存命中复用或 loader 产出）
     */
    public <T> T execute(String lockKey, Supplier<CacheLookup> cacheRead,
                         Supplier<T> loader, Consumer<T> cacheWrite) {
        long deadline = System.currentTimeMillis()
                + CacheConstants.SINGLE_FLIGHT_WAIT_SECONDS * 1000L;
        while (System.currentTimeMillis() < deadline) {
            CacheLookup lookup = cacheRead.get();
            if (lookup.hit()) {
                // 持锁者已回填——等待者直接复用
                return castValue(lookup.value());
            }
            Object lock = acquire(lockKey);
            if (ObjectUtil.isNotNull(lock)) {
                try {
                    // double-check：持锁后二次读（前一个持锁者可能刚回填）
                    CacheLookup second = cacheRead.get();
                    if (second.hit()) {
                        return castValue(second.value());
                    }
                    T value = loader.get();
                    cacheWrite.accept(value);
                    return value;
                } finally {
                    release(lock);
                }
            }
            sleepQuietly(50L);
        }
        // 等待超时——直穿执行不回填（fail-open 不阻塞业务）
        return loader.get();
    }

    private @Nullable Object acquire(String lockKey) {
        try {
            if (ObjectUtil.isNotNull(redisson)) {
                RLock rLock = redisson.getLock(lockKey);
                // tryLock(waitTime=0) 立即成败且不设 leaseTime——watchdog 自动续期
                return rLock.tryLock(0, TimeUnit.SECONDS) ? rLock : null;
            }
            ReentrantLock local = acquireLocalLock(lockKey);
            return ObjectUtil.isNotNull(local) && local.tryLock() ? local : null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            // 锁通道异常——返回 null 走超时语义（fail-open）
            return null;
        }
    }

    private void release(@Nullable Object lock) {
        try {
            if (lock instanceof RLock rLock) {
                if (rLock.isHeldByCurrentThread()) {
                    rLock.unlock();
                }
            } else if (lock instanceof ReentrantLock local && local.isHeldByCurrentThread()) {
                local.unlock();
            }
        } catch (Exception e) {
            // 解锁失败不阻塞（watchdog 超时自愈/连接断开自动过期）
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T castValue(@Nullable Object value) {
        return (T) value;
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
