package com.lvpb.scorpio.framework.cache.store;

import org.jspecify.annotations.Nullable;

/**
 * 缓存值信封（24 号 Q7——三 store 统一信封）
 *
 * <p><b>统一信封的两个职责</b>：① MULTI 的 L1 逐条目 TTL（null 值短 TTL 与普通值
 * 共存一个结构——Caffeine Expiry 按条目读本字段）；② 空值占位（L1 Caffeine 不容
 * null 值——cacheNull 开启时 nullValue=true 的信封对象占位，读出还原 null 语义）。</p>
 *
 * <p><b>类型承载</b>：泛型参数为该缓存的声明值类型（Q7 声明类型反序列化——
 * TypedCacheCodec 按参数化信封 JavaType 编解码，value 字段类型保真零落盘）。</p>
 *
 * <p>纯 Redis 模式 localTtlNanos 冗余但无害（结构同构）；不可变。</p>
 *
 * @param value         缓存值（nullValue=true 时为 null）
 * @param localTtlNanos L1 逐条目 TTL（纳秒——写入时按 nullValue 选用 nullTtl/localTtl）
 * @param nullValue     空值信封标记（命中空值≠未命中——CacheLookup.hit 语义分界）
 * @author lvpb
 */
public record CacheEntry<T>(@Nullable T value, long localTtlNanos, boolean nullValue) {

    /**
     * 空值信封构造（nullTtl 短 TTL——防穿透场景的占位条目）。
     *
     * @param nullTtl 空值 TTL
     * @return 空值信封
     */
    public static CacheEntry<Object> nullEntry(long nullTtl) {
        return new CacheEntry<>(null, nullTtl, true);
    }

    /**
     * 实值信封构造。
     *
     * @param value   实值
     * @param localTtl L1 TTL
     * @return 实值信封
     * @param <T> 值类型
     */
    public static <T> CacheEntry<T> of(@Nullable T value, long localTtl) {
        return new CacheEntry<>(value, localTtl, false);
    }
}
