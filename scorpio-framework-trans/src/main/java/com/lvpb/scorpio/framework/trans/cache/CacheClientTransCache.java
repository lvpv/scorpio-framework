package com.lvpb.scorpio.framework.trans.cache;

import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.cache.store.CacheMode;
import com.lvpb.scorpio.framework.trans.config.ScorpioTransProperties;
import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Objects;

/**
 * cache 在场时的翻译缓存。固定走 GLOBAL 视角，租户段写在业务键里，避免环境身份把无租户写成 1。
 *
 * <p>字典与展示名是两个缓存名。本类只在 cache 桥里加载。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class CacheClientTransCache implements TransCache {

    private final CacheClient cacheClient;

    /**
     * @param cacheClient 缓存客户端
     * @param properties  配置（cache-ttl）
     */
    public CacheClientTransCache(CacheClient cacheClient, ScorpioTransProperties properties) {
        this.cacheClient = cacheClient.forGlobal();
        Duration ttl = Objects.isNull(properties.getCacheTtl()) ? Duration.ofMinutes(5) : properties.getCacheTtl();
        register(TransConstants.CACHE_NAME_DICT, ttl);
        register(TransConstants.CACHE_NAME_NAME, ttl);
        log.info("[scorpio][trans] 翻译缓存走受管通道（GLOBAL 视角，字典与展示名分缓存，TTL {}）", ttl);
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
        return cacheClient.get(TransCacheKey.cacheNameOf(key), TransCacheKey.businessKey(key), String.class);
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
        cacheClient.put(TransCacheKey.cacheNameOf(key), TransCacheKey.businessKey(key), label);
    }

    /**
     * 清掉字典翻译缓存。
     *
     * {@inheritDoc}
     */
    @Override
    public void clearDict() {
        cacheClient.clear(TransConstants.CACHE_NAME_DICT);
    }

    /**
     * 清掉名称翻译缓存。
     *
     * {@inheritDoc}
     */
    @Override
    public void clearName() {
        cacheClient.clear(TransConstants.CACHE_NAME_NAME);
    }

    private void register(String name, Duration ttl) {
        cacheClient.register(CacheDefinition.of(
                name,
                CacheScope.GLOBAL,
                CacheMode.MULTI,
                String.class,
                ttl,
                ttl,
                10_000L,
                false,
                Duration.ofSeconds(30),
                true));
    }
}
