package com.lvpb.scorpio.framework.trans.cache;

import com.lvpb.scorpio.framework.trans.config.ScorpioTransProperties;
import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 有上限的进程内缓存。cache 模块缺席时使用，不引入 Caffeine 或 Redisson。
 *
 * <p>无租户写入 GLOBAL 段。{@code clearDict} 不清展示名。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class InProcessTransCache implements TransCache {

    /**
     * 条目上限。超出先清过期项，仍超出则淘汰到一半。
     */
    private static final int MAX_ENTRIES = 10_000;

    private final Map<String, Entry> store = new ConcurrentHashMap<>();
    private final Duration ttl;

    /**
     * @param properties 配置（cache-ttl）
     */
    public InProcessTransCache(ScorpioTransProperties properties) {
        this.ttl = properties.getCacheTtl();
    }

    /**
     * 按键读取。
     *
     * {@inheritDoc}
     *
     * @param key 键
     * @return 文本
     */
    @Override
    public @Nullable String get(TransCacheKey key) {
        String storageKey = storageKey(key);
        Entry entry = store.get(storageKey);
        if (Objects.isNull(entry)) {
            return null;
        }
        if (entry.expireAt < System.currentTimeMillis()) {
            store.remove(storageKey);
            return null;
        }
        return entry.label;
    }

    /**
     * 写入。
     *
     * {@inheritDoc}
     *
     * @param key 键
     * @param label 标签
     */
    @Override
    public void put(TransCacheKey key, String label) {
        if (Objects.isNull(key) || Objects.isNull(label)) {
            return;
        }
        if (store.size() >= MAX_ENTRIES) {
            evictCold();
        }
        long ttlMillis = Objects.isNull(ttl) ? Duration.ofMinutes(5).toMillis() : ttl.toMillis();
        store.put(storageKey(key), new Entry(label, System.currentTimeMillis() + Math.max(ttlMillis, 0)));
    }

    /**
     * 清掉字典翻译缓存。
     *
     * {@inheritDoc}
     */
    @Override
    public void clearDict() {
        clearCacheName(TransConstants.CACHE_NAME_DICT);
    }

    /**
     * 清掉名称翻译缓存。
     *
     * {@inheritDoc}
     */
    @Override
    public void clearName() {
        clearCacheName(TransConstants.CACHE_NAME_NAME);
    }

    private void clearCacheName(String cacheName) {
        String prefix = cacheName + '\0';
        store.keySet().removeIf(key -> key.startsWith(prefix));
    }

    private void evictCold() {
        long now = System.currentTimeMillis();
        store.entrySet().removeIf(entry -> entry.getValue().expireAt < now);
        if (store.size() < MAX_ENTRIES) {
            return;
        }
        int toRemove = store.size() - MAX_ENTRIES / 2;
        Iterator<String> iterator = store.keySet().iterator();
        while (iterator.hasNext() && toRemove > 0) {
            iterator.next();
            iterator.remove();
            toRemove--;
        }
    }

    private static String storageKey(TransCacheKey key) {
        return TransCacheKey.cacheNameOf(key) + '\0' + TransCacheKey.businessKey(key);
    }

    private record Entry(String label, long expireAt) {
    }
}
