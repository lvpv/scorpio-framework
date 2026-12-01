package com.lvpb.scorpio.framework.cache.store;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.cache.codec.TypedCacheCodec;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RMapCache;
import org.redisson.api.RedissonClient;
import tools.jackson.core.JacksonException;

import java.time.Duration;

import java.util.concurrent.TimeUnit;

/**
 * 纯 Redis L2 存储（24 号 Q3 默认模式——RMapCache per-entry TTL）
 *
 * <p><b>结构形态</b>：每缓存一个 RMapCache（结构名={@code scorpio:{app}:{cacheName}}），
 * 逻辑 key 作 map key、信封作 map value——<b>per-entry TTL</b>（fastPut 显式 TTL）
 * 是空值短 TTL 与普通值长 TTL 共存一个结构的正解（Q2 选 Redisson 的核心理由）。
 * codec 为参数化信封 TypedCacheCodec（Q7 声明类型）。</p>
 *
 * <p><b>底座缺席</b>（RedissonClient null）：读恒 miss 写 no-op——fail-open 穿透，
 * 装配日志已明示（不抛错不阻塞业务——缓存类 fail-open 宪法）。</p>
 *
 * <p><b>损坏自愈</b>：Jackson 反序列化异常（类型演进不兼容）→ 删除损坏条目 +
 * miss 返回；其他异常（连接类）上抛由调用方 fail-open。</p>
 *
 * @author lvpb
 */
public class RedisCacheStore implements CacheStore {

    private final @Nullable RMapCache<String, Object> mapCache;
    private final CacheDefinition definition;

    /**
     * 构造注入。
     *
     * @param redisson   Redisson 客户端（可空——缺席降级 no-op/miss）
     * @param mapName    RMapCache 结构名（物理前缀 scorpio:{app}:{cacheName}）
     * @param codec      参数化信封 codec
     * @param definition 缓存定义（TTL 单源）
     */
    public RedisCacheStore(@Nullable RedissonClient redisson, String mapName,
                           TypedCacheCodec codec, CacheDefinition definition) {
        this.mapCache = ObjectUtil.isNull(redisson) ? null
                : redisson.getMapCache(mapName, codec);
        this.definition = definition;
    }

    /**
     * 读（损坏自愈内聚）。
     *
     * @param key 逻辑 key
     * @return 查找结果
     */
    @Override
    @SuppressWarnings("unchecked")
    public CacheLookup get(String key) {
        if (ObjectUtil.isNull(mapCache)) {
            return CacheLookup.miss();
        }
        try {
            Object raw = mapCache.get(key);
            if (ObjectUtil.isNull(raw)) {
                return CacheLookup.miss();
            }
            CacheEntry<Object> entry = (CacheEntry<Object>) raw;
            return CacheLookup.hit(entry.nullValue() ? null : entry.value());
        } catch (Exception e) {
            if (isCorruption(e)) {
                // 类型演进不兼容——删损坏条目回源重建（Q7 损坏自愈）
                mapCache.remove(key);
                return CacheLookup.miss();
            }
            throw e;
        }
    }

    /**
     * 写（per-entry TTL——空值 nullTtl/实值 redisTtl）。
     *
     * @param key       逻辑 key
     * @param value      值
     * @param nullValue 空值标记
     */
    @Override
    public void put(String key, @Nullable Object value, boolean nullValue) {
        if (ObjectUtil.isNull(mapCache)) {
            return;
        }
        Duration ttl = nullValue ? definition.nullTtl() : definition.redisTtl();
        CacheEntry<Object> entry = nullValue
                ? CacheEntry.nullEntry(definition.nullTtl().toNanos())
                : CacheEntry.of(value, definition.redisTtl().toNanos());
        // fastPut 仅 long+TimeUnit 形态（Redisson 4.8 API 现状）——Duration 直拆
        // 无 toMinutes/getSeconds 截断（旧平台 P1 坑免疫：全程亚秒精度毫秒传递）
        mapCache.fastPut(key, entry, ttl.toMillis(), TimeUnit.MILLISECONDS);
    }

    /**
     * 失效单键。
     *
     * @param key 逻辑 key
     */
    @Override
    public void evict(String key) {
        if (ObjectUtil.isNotNull(mapCache)) {
            mapCache.remove(key);
        }
    }

    /**
     * 清空整结构。
     */
    @Override
    public void clear() {
        if (ObjectUtil.isNotNull(mapCache)) {
            mapCache.clear();
        }
    }

    /**
     * 纯 L2 无订阅资源。
     */
    @Override
    public void close() {
        // RMapCache 生命周期归 Redisson 客户端——无实例级资源
    }

    private boolean isCorruption(Exception e) {
        Throwable current = e;
        for (int i = 0; i < 5 && ObjectUtil.isNotNull(current); i++) {
            if (current instanceof JacksonException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
