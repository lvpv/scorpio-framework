package com.lvpb.scorpio.framework.protection.lock;

import java.time.Duration;

/**
 * 业务互斥锁门面（编程式消费面）
 *
 * <p><b>watchdog 纪律</b>：tryLock(waitTime) 不设 leaseTime——锁自动续期，
 * unlock 释放；方法挂死由慢锁告警兜底（不阻塞）。</p>
 *
 * <p><b>Redis 缺席降级</b>：本地 ReentrantLock（单实例互斥语义完整闭合——
 * JVM 内天然串行）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public interface LockManager {

    /**
     * 尝试获取锁（可重入——同线程递归调用不阻塞）。
     *
     * @param key      锁键（调用方拼完整：scorpio:protection:lock:{digest}）
     * @param waitTime 等待窗
     * @return true 获取成功；false 超时
     */
    boolean tryLock(String key, Duration waitTime);

    /**
     * 释放锁（isHeldByCurrentThread 守卫——非持有方调用 no-op）。
     *
     * @param key 锁键
     */
    void unlock(String key);
}