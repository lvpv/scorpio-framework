package com.lvpb.scorpio.framework.cache.client;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.cache.definition.CacheRegistry;
import com.lvpb.scorpio.framework.cache.identity.CacheIdentity;
import com.lvpb.scorpio.framework.cache.identity.CacheIdentityProvider;
import com.lvpb.scorpio.framework.cache.key.CacheKeyResolver;
import com.lvpb.scorpio.framework.cache.lock.SingleFlight;
import com.lvpb.scorpio.framework.cache.store.CacheLookup;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RAtomicLong;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import tools.jackson.core.type.TypeReference;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 缓存门面默认实现（24 号 Q1——受管/注解共享内核的编程面）
 *
 * <p><b>与注解层的关系</b>：同一 Registry/KeyResolver/SingleFlight 注入——
 * 两通道语义零分叉（Q1 共享内核裁决的兑现点）。</p>
 *
 * <p><b>身份视图</b>：{@link #withIdentity}/{@link #forGlobal} 返回<b>不可变视图</b>
 * （持覆盖身份的新实例——非 ThreadLocal 无清理坑）；默认视图经 Provider 从
 * core 上下文实时解析。</p>
 *
 * <p><b>KV 直通底座纪律</b>：KV 通道是基础设施直通非缓存——Redisson 缺席时
 * <b>抛 IllegalStateException</b> 明确拒绝（fail-open 不适用：setIfAbsent 静默
 * no-op 会造成 nonce 防重放语义反转的静默事故——明确错误优于错误语义）。</p>
 *
 * @author lvpb
 */
public class DefaultCacheClient implements CacheClient {

    private final CacheRegistry registry;
    private final CacheIdentityProvider identityProvider;
    private final CacheKeyResolver keyResolver;
    private final SingleFlight singleFlight;
    private final @Nullable RedissonClient redisson;
    private final String appCode;
    private final @Nullable CacheIdentity fixedIdentity;

    /**
     * 构造注入（默认视图——身份经 Provider 实时解析）。
     *
     * @param registry         注册表枢纽
     * @param identityProvider 身份 SPI
     * @param keyResolver      key 解析器
     * @param singleFlight     击穿互斥
     * @param redisson         Redisson 客户端（KV 直通必需；可空——受管 LOCAL 形态可无）
     * @param appCode          应用编码（锁键结构前缀用）
     */
    public DefaultCacheClient(CacheRegistry registry, CacheIdentityProvider identityProvider,
                              CacheKeyResolver keyResolver, SingleFlight singleFlight,
                              @Nullable RedissonClient redisson, String appCode) {
        this(registry, identityProvider, keyResolver, singleFlight, redisson, appCode, null);
    }

    private DefaultCacheClient(CacheRegistry registry, CacheIdentityProvider identityProvider,
                                CacheKeyResolver keyResolver, SingleFlight singleFlight,
                                @Nullable RedissonClient redisson, String appCode,
                                @Nullable CacheIdentity fixedIdentity) {
        this.registry = registry;
        this.identityProvider = identityProvider;
        this.keyResolver = keyResolver;
        this.singleFlight = singleFlight;
        this.redisson = redisson;
        this.appCode = appCode;
        this.fixedIdentity = fixedIdentity;
    }

    // ==================== 受管通道 ====================

    @Override
    public <T> T get(String cacheName, String key, Class<T> type, Supplier<T> loader) {
        return getInternal(cacheName, key, loader);
    }

    @Override
    public <T> T get(String cacheName, String key, TypeReference<T> type, Supplier<T> loader) {
        return getInternal(cacheName, key, loader);
    }

    @Override
    public <T> @Nullable T get(String cacheName, String key, Class<T> type) {
        return getInternal(cacheName, key, null);
    }

    @Override
    public void put(String cacheName, String key, @Nullable Object value) {
        CacheRegistry.CacheRuntime runtime = registry.runtime(cacheName);
        Optional<String> logicalKey = keyResolver.resolveBusinessKey(
                runtime.definition(), currentIdentity(), key);
        if (logicalKey.isEmpty()) {
            // 身份缺失——put 拒写（与读穿透同语义：宁可不缓存不可串数据）
            runtime.recordIdentityPenetration();
            return;
        }
        boolean nullValue = ObjectUtil.isNull(value);
        if (nullValue && !runtime.definition().cacheNull()) {
            return;
        }
        runtime.store().put(logicalKey.orElseThrow(), value, nullValue);
        runtime.recordPut();
    }

    @Override
    public void evict(String cacheName, String key) {
        CacheRegistry.CacheRuntime runtime = registry.runtime(cacheName);
        Optional<String> logicalKey = keyResolver.resolveBusinessKey(
                runtime.definition(), currentIdentity(), key);
        logicalKey.ifPresent(k -> {
            runtime.store().evict(k);
            runtime.recordEviction();
        });
    }

    @Override
    public void clear(String cacheName) {
        CacheRegistry.CacheRuntime runtime = registry.runtime(cacheName);
        runtime.store().clear();
        runtime.recordEviction();
    }

    @Override
    public void register(CacheDefinition definition) {
        registry.register(definition);
    }

    @Override
    public CacheClient withIdentity(@Nullable Long tenantId, @Nullable Long userId) {
        // 二元重载（TENANT_USER_ORG 档将因缺 org 穿透——Q4-Ext javadoc 明示）
        return new DefaultCacheClient(registry, identityProvider, keyResolver, singleFlight,
                redisson, appCode, new CacheIdentity(tenantId, userId, null));
    }

    @Override
    public CacheClient withIdentity(@Nullable Long tenantId, @Nullable Long userId, @Nullable Long orgId) {
        return new DefaultCacheClient(registry, identityProvider, keyResolver, singleFlight,
                redisson, appCode, new CacheIdentity(tenantId, userId, orgId));
    }

    @Override
    public CacheClient forGlobal() {
        return new DefaultCacheClient(registry, identityProvider, keyResolver, singleFlight,
                redisson, appCode, CacheIdentity.GLOBAL_IDENTITY);
    }

    @Override
    public CacheStats stats(String cacheName) {
        long[] counters = registry.runtime(cacheName).counters();
        return new CacheStats(counters[0], counters[1], counters[2], counters[3], counters[4], counters[5]);
    }

    @Override
    public String keyOf(String cacheName, String key) {
        CacheRegistry.CacheRuntime runtime = registry.runtime(cacheName);
        Optional<String> logicalKey = keyResolver.resolveBusinessKey(
                runtime.definition(), currentIdentity(), key);
        return "structure=" + structureName(cacheName) + " | entry=" + logicalKey.orElse("(identity-miss)");
    }

    // ==================== KV 直通 ====================

    @Override
    public boolean setIfAbsent(String key, String value, Duration ttl) {
        // Duration 形态非废弃（trySet(V,long,TimeUnit) 已废弃——用户审查回填）
        return kvBucket(key).setIfAbsent(value, ttl);
    }

    @Override
    public void set(String key, String value, Duration ttl) {
        kvBucket(key).set(value, ttl);
    }

    @Override
    public @Nullable String get(String key) {
        return kvBucket(key).get();
    }

    @Override
    public void delete(String key) {
        kvBucket(key).delete();
    }

    @Override
    public boolean expire(String key, Duration ttl) {
        return kvBucket(key).expire(ttl);
    }

    @Override
    public long increment(String key, Duration ttl) {
        requireRedisson();
        RAtomicLong counter = Objects.requireNonNull(redisson).getAtomicLong(key);
        long value = counter.incrementAndGet();
        // 固定窗语义：首次自增原子设置窗口，后续不重置（24 号 Q10 增补语义）；
        // expireIfNotSet 返回值=true（本次设置了 TTL）为正常首窗路径，false（已有窗口）
        // 按固定窗语义忽略——返回值在此无消费语义（显式注释防"未用返回值"误判）
        counter.expireIfNotSet(ttl);
        return value;
    }

    // ==================== 内部 ====================

    @SuppressWarnings("unchecked")
    private <T> T getInternal(String cacheName, String businessKey, @Nullable Supplier<T> loader) {
        CacheRegistry.CacheRuntime runtime = registry.runtime(cacheName);
        CacheIdentity identity = currentIdentity();
        Optional<String> logicalKey = keyResolver.resolveBusinessKey(
                runtime.definition(), identity, businessKey);
        if (logicalKey.isEmpty()) {
            // 身份缺失穿透（Q4：不缓存直接执行——安全方向）
            runtime.recordIdentityPenetration();
            return ObjectUtil.isNull(loader) ? null : loader.get();
        }
        String entryKey = logicalKey.orElseThrow();
        CacheLookup lookup = safeLookup(runtime, entryKey);
        if (lookup.hit()) {
            runtime.recordHit();
            return (T) lookup.value();
        }
        if (ObjectUtil.isNull(loader)) {
            runtime.recordLoaderMiss();
            return null;
        }
        runtime.recordLoaderMiss();
        if (!runtime.definition().sync()) {
            // 关单飞——直跑回填
            T value = loader.get();
            writeBack(runtime, entryKey, value);
            return value;
        }
        // 单飞（lockKey=结构名:逻辑key:lock 全段——RLock 全局键空间隔离）
        String lockKey = keyResolver.lockKey(structureName(cacheName), entryKey);
        return singleFlight.execute(lockKey,
                () -> safeLookup(runtime, entryKey),
                loader,
                value -> writeBack(runtime, entryKey, value));
    }

    private void writeBack(CacheRegistry.CacheRuntime runtime, String entryKey, @Nullable Object value) {
        try {
            boolean nullValue = ObjectUtil.isNull(value);
            if (nullValue && !runtime.definition().cacheNull()) {
                return;
            }
            runtime.store().put(entryKey, value, nullValue);
            runtime.recordPut();
        } catch (Exception e) {
            runtime.recordFailure();
        }
    }

    private CacheLookup safeLookup(CacheRegistry.CacheRuntime runtime, String entryKey) {
        try {
            return runtime.lookup(entryKey);
        } catch (Exception e) {
            // 读取失败——fail-open 穿透 + 计数（不阻塞业务）
            runtime.recordFailure();
            return CacheLookup.miss();
        }
    }

    private CacheIdentity currentIdentity() {
        if (ObjectUtil.isNotNull(fixedIdentity)) {
            return fixedIdentity;
        }
        return identityProvider.resolve();
    }

    private String structureName(String cacheName) {
        return "scorpio:" + appCode + ":" + cacheName;
    }

    private RBucket<String> kvBucket(String key) {
        requireRedisson();
        // StringCodec 显式——KV 直通只存 String（Q7 三通道纪律）
        return Objects.requireNonNull(redisson).getBucket(key,
                org.redisson.client.codec.StringCodec.INSTANCE);
    }

    private void requireRedisson() {
        if (ObjectUtil.isNull(redisson)) {
            throw new IllegalStateException("KV 直通通道需要 Redisson 底座——请引入 scorpio-framework-cache"
                    + " 且 Redis 在场（受管 LOCAL 模式不提供 KV 通道）");
        }
    }
}
