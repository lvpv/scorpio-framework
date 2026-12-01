package com.lvpb.scorpio.framework.trans.cache;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.trans.config.ScorpioTransProperties;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内翻译缓存（33 号 Q5——CacheClient 缺席时的保底简版）。
 *
 * <p><b>定位</b>：降级保险丝非推荐形态（用户确认基本都引 cache——
 * 单机无 Redis 时不至于不可用）。ConcurrentHashMap+过期时间戳+惰性清理
 * （get 时清过期项——不起清理线程，简版定位）。</p>
 *
 * <p><b>租户语义</b>（评审 P1-5 统一——与 CacheClientTransCache 的 TENANT 档
 * fail-safe 穿透对齐）：<b>无租户上下文（tenantId=null）时不缓存直接 miss</b>
 * ——宁可不缓存不可串数据（穿透=性能损失，共享缓存=泄漏方向）。原实现拼
 * "global" 段照常缓存，与受管通道"缺租户穿透"语义不对称（javadoc 却声称
 * 一致——已修正）。有租户时正常拼租户段隔离。</p>
 *
 * <p><b>边界</b>：单实例有效——集群部署下字典变更只失效本实例
 * （其他实例等 TTL 到期）。集群场景请引 cache 模块（自动切受管通道）。</p>
 *
 * @author lvpb
 */
public class InProcessTransCache implements TransCache {

    private final Map<String, Entry> store = new ConcurrentHashMap<>();
    private final Duration ttl;

    /**
     * 容量上限（P1-27 修复：高基数 value 场景写入后不再读取的冷条目永不清理
     * ——降级形态下长运行进程内存无界增长；超限时整批清扫过期项，仍超则
     * 随机驱逐——缓存本可丢（穿透回源），内存安全优先）
     */
    private static final int MAX_ENTRIES = 10_000;

    /**
     * 构造注入。
     *
     * @param properties 配置面（cache-ttl）
     */
    public InProcessTransCache(ScorpioTransProperties properties) {
        this.ttl = properties.getCacheTtl();
    }

    @Override
    public @Nullable String get(TransCacheKey key) {
        String cacheKey = keyOf(key);
        if (ObjectUtil.isNull(cacheKey)) {
            return null; // 无租户上下文：穿透不缓存（P1-5——与受管通道 TENANT 档对齐）
        }
        Entry entry = store.get(cacheKey);
        if (ObjectUtil.isNull(entry)) {
            return null;
        }
        if (entry.expireAt < System.currentTimeMillis()) {
            store.remove(cacheKey); // 惰性清理
            return null;
        }
        return entry.label;
    }

    @Override
    public void put(TransCacheKey key, String label) {
        String cacheKey = keyOf(key);
        if (ObjectUtil.isNull(cacheKey)) {
            return; // 无租户上下文：不缓存（穿透语义）
        }
        if (store.size() >= MAX_ENTRIES) {
            evictCold();
        }
        store.put(cacheKey, new Entry(label, System.currentTimeMillis() + ttl.toMillis()));
    }

    /**
     * 冷条目清扫（超限时：先清过期项——写后从未读的条目过期后只有此路径
     * 回收；仍超限则随机驱逐至半量，穿透回源语义下缓存丢失可接受）。
     */
    private void evictCold() {
        long now = System.currentTimeMillis();
        store.entrySet().removeIf(e -> e.getValue().expireAt < now);
        if (store.size() >= MAX_ENTRIES) {
            int toRemove = store.size() - MAX_ENTRIES / 2;
            java.util.Iterator<String> it = store.keySet().iterator();
            while (it.hasNext() && toRemove > 0) {
                it.next();
                it.remove();
                toRemove--;
            }
        }
    }

    @Override
    public void clearAll() {
        store.clear();
    }

    /**
     * 缓存键（null=无租户上下文穿透）。
     */
    private @Nullable String keyOf(TransCacheKey key) {
        if (ObjectUtil.isNull(key.tenantId())) {
            return null; // P1-5：缺租户不缓存（原 "global" 段与受管通道穿透语义不对称——已统一）
        }
        return key.tenantId() + ":" + key.providerKey() + ":" + key.type() + ":" + key.value();
    }

    /**
     * 缓存条目（标签+过期时间戳）。
     */
    private record Entry(String label, long expireAt) {
    }
}
