package com.lvpb.scorpio.framework.cache.store;

import org.jspecify.annotations.Nullable;

/**
 * 缓存存储通道接口（三实现统一契约）
 *
 * <p>实现方：{@link RedisCacheStore}（纯 L2）/ {@link LocalCacheStore}（纯 L1）/
 * {@link MultiLevelCacheStore}（双级+广播）。读写全部经信封 {@link CacheEntry}，
 * TTL 按 {@code CacheDefinition} 内聚计算（put 不传 TTL——定义单源纪律）。</p>
 *
 * <p><b>损坏自愈</b>：get 遇 Jackson 反序列化异常（类型演进不兼容）→
 * 删除损坏条目 + 返回 miss（调用方走 loader 重建）；连接类异常上抛由切面按
 * fail-open 处理（不自愈误删——损坏与失联语义分界）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public interface CacheStore {

    /**
     * 读缓存（含空值命中——CacheLookup.hit 分界）。
     *
     * @param key 物理 key 的逻辑段（信封内 key——不含前缀，前缀由 RMapCache 结构名承载）
     * @return 查找结果（hit/value 语义见 CacheLookup）
     */
    CacheLookup get(String key);

    /**
     * 写缓存（TTL 按定义计算：nullValue 用 nullTtl、实值按模式用 redisTtl/localTtl）。
     *
     * @param key       逻辑 key
     * @param value     值（可 null——nullValue=true 时空值信封占位）
     * @param nullValue 空值信封标记
     */
    void put(String key, @Nullable Object value, boolean nullValue);

    /**
     * 失效单键。
     *
     * @param key 逻辑 key
     */
    void evict(String key);

    /**
     * 清空整缓存。
     */
    void clear();

    /**
     * 释放资源（MULTI 订阅反注册等——@PreDestroy 语义）。
     */
    void close();
}