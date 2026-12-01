package com.lvpb.scorpio.framework.trans.cache;

/**
 * 翻译缓存 SPI（33 号 Q5——薄接口 3 方法，无逐键 evict）。
 *
 * <p><b>两实现装配分派</b>（Q1 可选增强语义）：CacheClient 在场 →
 * {@code CacheClientTransCache}（受管通道——TENANT 档租户锚+MULTI 广播
 * 失效+TTL 按注册定义）；缺席 → {@code InProcessTransCache}（进程内
 * 简版保底——ConcurrentHashMap+过期时间戳+定期清理）。</p>
 *
 * <p><b>失效语义</b>：字典变更低频整清（DictChangedEvent → clearAll）
 * ——比逐键 evict 简单一个数量级且不会漏；TTL 兜底。</p>
 *
 * @author lvpb
 */
public interface TransCache {

    /**
     * 读单值。
     *
     * @param key 缓存键（租户锚内建）
     * @return 标签（null=miss）
     */
    @org.jspecify.annotations.Nullable
    String get(TransCacheKey key);

    /**
     * 写单值（TTL 按 cache-ttl 配置）。
     *
     * @param key   缓存键
     * @param label 标签
     */
    void put(TransCacheKey key, String label);

    /**
     * 整清（字典变更失效——MULTI 模式自动广播多实例全失效）。
     */
    void clearAll();
}
