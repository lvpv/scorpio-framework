package com.lvpb.scorpio.framework.cache.store;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import org.jspecify.annotations.Nullable;
import java.util.Objects;

/**
 * 纯进程内 L1 存储（Caffeine 逐条目 Expiry）
 *
 * <p><b>逐条目 TTL</b>：自定义 Expiry 读信封 localTtlNanos——空值信封短 TTL 与
 * 普通值长 TTL 共存一个结构；<b>读不续命</b>
 * （expireAfterRead 返回永续——L1 语义为固定窗口非滑动窗口）。</p>
 *
 * <p><b>空值占位</b>：Caffeine 不容 null 值——cacheNull 场景 nullValue=true 信封
 * 对象占位，读出还原 null 语义（hit(null)，CacheLookup 分界）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class LocalCacheStore implements CacheStore {

    private final Cache<String, CacheEntry<Object>> localCache;
    private final CacheDefinition definition;

    /**
     * 构造注入。
     *
     * @param definition 缓存定义（容量/逐条目 TTL 单源）
     */
    public LocalCacheStore(CacheDefinition definition) {
        this.definition = definition;
        this.localCache = Caffeine.newBuilder()
                .maximumSize(definition.localMaxSize())
                .expireAfter(new EntryTtlExpiry())
                .build();
    }

    /**
     * 读（信封解包——空值命中还原 null）。
     *
     * @param key 逻辑 key
     * @return 查找结果
     */
    @Override
    public CacheLookup get(String key) {
        CacheEntry<Object> entry = localCache.getIfPresent(key);
        if (Objects.isNull(entry)) {
            return CacheLookup.miss();
        }
        return CacheLookup.hit(entry.nullValue() ? null : entry.value());
    }

    /**
     * 写（信封按 nullValue 选 nullTtl/localTtl 占位）。
     *
     * @param key       逻辑 key
     * @param value     值
     * @param nullValue 空值标记
     */
    @Override
    public void put(String key, @Nullable Object value, boolean nullValue) {
        localCache.put(key, nullValue
                ? CacheEntry.<Object>nullEntry(definition.nullTtl().toNanos())
                : CacheEntry.of(value, definition.localTtl().toNanos()));
    }

    /**
     * 条件回填。L2 命中写入 L1 时不覆盖已有值。
     *
     * @param key       逻辑 key
     * @param value     值
     * @param nullValue 空值标记
     * @return true 已写入（false=已存在未覆盖）
     */
    public boolean putIfAbsent(String key, @Nullable Object value, boolean nullValue) {
        if (localCache.asMap().containsKey(key)) {
            return false;
        }
        localCache.put(key, nullValue
                ? CacheEntry.<Object>nullEntry(definition.nullTtl().toNanos())
                : CacheEntry.of(value, definition.localTtl().toNanos()));
        return true;
    }

    /**
     * 失效单键。
     *
     * @param key 逻辑 key
     */
    @Override
    public void evict(String key) {
        localCache.invalidate(key);
    }

    /**
     * 清空本地全量。
     */
    @Override
    public void clear() {
        localCache.invalidateAll();
    }

    /**
     * 纯本地无订阅资源。
     */
    @Override
    public void close() {
        localCache.cleanUp();
    }

    /**
     * 逐条目 TTL 策略（信封 localTtlNanos 驱动——读不续命）。
     */
    private static final class EntryTtlExpiry implements Expiry<String, CacheEntry<Object>> {

        /**
         * 新建条目后的剩余存活时间，取信封上的 TTL。
         *
         * @param key 键
         * @param entry 信封
         * @param currentTime 当前时间，纳秒
         * @return 剩余纳秒
         */
        @Override
        public long expireAfterCreate(String key, CacheEntry<Object> entry, long currentTime) {
            return entry.localTtlNanos();
        }

        /**
         * 更新后仍取信封上的 TTL，读取不续期。
         *
         * @param key 键
         * @param entry 信封
         * @param currentTime 当前时间，纳秒
         * @param currentDuration 当前剩余时间
         * @return 剩余纳秒
         */
        @Override
        public long expireAfterUpdate(String key, CacheEntry<Object> entry,
                                      long currentTime, long currentDuration) {
            return entry.localTtlNanos();
        }

        /**
         * 读取不续期。
         *
         * @param key 键
         * @param entry 信封
         * @param currentTime 当前时间，纳秒
         * @param currentDuration 当前剩余时间
         * @return 当前剩余纳秒
         */
        @Override
        public long expireAfterRead(String key, CacheEntry<Object> entry,
                                    long currentTime, long currentDuration) {
            // 读不续命（L1 固定窗口语义）
            return currentDuration;
        }
    }
}