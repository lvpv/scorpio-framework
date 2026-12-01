package com.lvpb.scorpio.framework.cache.store;

/**
 * 缓存存储模式（24 号 Q3 裁决——三模式，REDIS 默认）
 *
 * <p><b>06 号宪法衔接</b>："REDIS 模式默认"为 06 号 cache 行原话——本枚举默认值
 * 与之对齐；MULTI 的 L1 一致性代价由业务 opt-in 显式接受。</p>
 *
 * <p><b>底座缺席降级</b>（RedissonClient 不在场——无 Redis 部署）：LOCAL 正常运转；
 * REDIS 读恒 miss 写 no-op（fail-open 穿透，装配日志已明示）；MULTI 降级为仅 L1
 * 形态（本地缓存继续干活，广播/回填缺席）。</p>
 *
 * @author lvpb
 */
public enum CacheMode {

    /**
     * 纯进程内（Caffeine——无 Redis 需求，测试/单实例场景）
     */
    LOCAL,

    /**
     * 纯 Redis L2（默认——RMapCache per-entry TTL，无广播零一致性负担）
     */
    REDIS,

    /**
     * 双级 L1+L2+失效广播（opt-in：L1 Caffeine + L2 RMapCache + RTopic 三防线；
     * 启动强制 localTtl≤redisTtl——最坏陈旧窗口上界）
     */
    MULTI
}
