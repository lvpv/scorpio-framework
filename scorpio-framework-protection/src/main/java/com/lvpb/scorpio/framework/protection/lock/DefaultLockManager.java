package com.lvpb.scorpio.framework.protection.lock;

import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 锁门面默认实现（25 号 Q7——Redisson watchdog / 本地降级双通道）
 *
 * <p><b>watchdog 纪律</b>：{@code tryLock(waitTime, unit)} <b>不带
 * leaseTime</b>——Redisson watchdog 自动续期（锁随持锁线程存活——方法多长
 * 锁多长）；unlock 即释放。挂死风险由切面慢锁告警（30s WARN）兜底。</p>
 *
 * <p><b>本地降级</b>：Redisson 缺席 → {@code ConcurrentHashMap<String,
 * ReentrantLock>}——单实例互斥语义完整闭合（同 JVM 天然串行）。</p>
 *
 * @author lvpb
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

    @Override
    public boolean tryLock(String key, Duration waitTime) {
        if (ObjectUtil.isNull(redisson)) {
            // 41 号遗留⑥（三B-P2）：本地降级忽略 waitTime——原 tryLock() 无参
            // 即时返回，与 Redisson 分支的 tryLock(waitTime) 语义不一致
            // （配置了等待时间的调用在本地形态被静默砍成零等待）。补齐同语义
            // 有界等待（超时 false）。
            if (ObjectUtil.isNull(waitTime) || waitTime.isNegative() || waitTime.isZero()) {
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

    @Override
    public void unlock(String key) {
        if (ObjectUtil.isNull(redisson)) {
            ReentrantLock local = localLocks.get(key);
            if (ObjectUtil.isNotNull(local) && local.isHeldByCurrentThread()) {
                local.unlock();
                // 41 号遗留⑥（三B-P2）：键空间无界——业务键（订单号等）一次性
                // 使用后 ReentrantLock 永驻 map（长运行进程内存缓慢泄漏）。
                // 解锁后清理：仅当无持有人且无等待者时移除；存在竞争窗口时
                // （另一线程刚 computeIfAbsent 拿到引用尚未 tryLock）该键
                // 留待下一轮解锁清理——最终收敛，不泄漏。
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
