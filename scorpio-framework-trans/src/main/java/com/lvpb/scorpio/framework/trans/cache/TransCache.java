package com.lvpb.scorpio.framework.trans.cache;

import org.jspecify.annotations.Nullable;

/**
 * 翻译缓存。字典与展示名分开清理。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface TransCache {

    /**
     * @param key 缓存键
     * @return 命中的标签；未命中为 null
     */
    @Nullable
    String get(TransCacheKey key);

    /**
     * @param key   缓存键
     * @param label 标签
     */
    void put(TransCacheKey key, String label);

    /**
     * 只清字典缓存。
     */
    void clearDict();

    /**
     * 只清展示名缓存。
     */
    void clearName();
}
