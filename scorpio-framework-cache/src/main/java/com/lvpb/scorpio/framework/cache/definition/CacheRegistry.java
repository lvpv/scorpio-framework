package com.lvpb.scorpio.framework.cache.definition;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.cache.codec.TypedCacheCodec;
import com.lvpb.scorpio.framework.cache.constant.CacheConstants;
import com.lvpb.scorpio.framework.cache.exception.CacheReason;
import com.lvpb.scorpio.framework.cache.store.CacheLookup;
import com.lvpb.scorpio.framework.cache.store.CacheMode;
import com.lvpb.scorpio.framework.cache.store.CacheStore;
import com.lvpb.scorpio.framework.cache.store.LocalCacheStore;
import com.lvpb.scorpio.framework.cache.store.MultiLevelCacheStore;
import com.lvpb.scorpio.framework.cache.store.RedisCacheStore;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RedissonClient;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * 缓存注册表枢纽（定义注册 fail-fast + 运行时句柄 + 五计数可观测）
 *
 * <p><b>注册校验</b>（Q5/Q7 fail-fast 纪律）：缓存名模式 / MULTI 强制
 * localTtl≤redisTtl / 同名十字段全等幂等·不等抛冲突（免疫旧平台"同名吞配置"
 * 类型污染与 forge"定义冲突启动炸弹"的模糊性——确定性异常码表达）。</p>
 *
 * <p><b>运行时句柄</b>：注册即按 mode 建缓存 store（REDIS/MULTI/LOCAL 三态），
 * 句柄内联六计数 LongAdder（hits/identityPenetrations/loaderMisses/puts/evictions/
 * failures——身份穿透与正常未命中分列，Q4 可观测裁决）。</p>
 *
 * <p><b>底座缺席</b>：Redisson 可空——REDIS 读恒 miss 写 no-op、MULTI 降级纯 L1
 * （fail-open 宪法——装配日志已明示，运行期不抛错）。</p>
 *
 * @author lvpb
 */
public class CacheRegistry {

    private final Map<String, CacheRuntime> runtimes = new ConcurrentHashMap<>();
    private final @Nullable RedissonClient redisson;
    private final String appCode;
    private final ObjectMapper mapper;

    /**
     * 构造注入。
     *
     * @param redisson Redisson 客户端（可空——底座缺席降级形态）
     * @param appCode  应用编码（物理 key 第二段/结构名/通道名共用）
     * @param mapper   Jackson 3 mapper（TypedCacheCodec 构建）
     */
    public CacheRegistry(@Nullable RedissonClient redisson, String appCode, ObjectMapper mapper) {
        this.redisson = redisson;
        this.appCode = appCode;
        this.mapper = mapper;
    }

    /**
     * 注册缓存定义（幂等全等 / 校验 fail-fast / 建运行时句柄）。
     *
     * @param definition 缓存定义
     * @return 运行时句柄
     */
    public CacheRuntime register(CacheDefinition definition) {
        validateName(definition);
        validateScope(definition);
        validateMultiTtl(definition);
        return runtimes.compute(definition.name(), (name, existing) -> {
            if (ObjectUtil.isNotNull(existing)) {
                if (!existing.definition().equals(definition)) {
                    throw new FrameworkException(CacheReason.CACHE_DEFINITION_CONFLICT,
                            "缓存名 " + name + " 已注册不同定义——请核对 @ScorpioCacheConfig 声明"
                                    + "（scope/mode/TTL/valueType 任一不同即冲突）", null);
                }
                // 全等幂等（多方法同缓存定义一致——合法复用）
                return existing;
            }
            return new CacheRuntime(definition, buildStore(definition));
        });
    }

    /**
     * 取运行时句柄（未注册 fail-fast——门面误用/注解拼写保护）。
     *
     * @param name 缓存名
     * @return 运行时句柄
     */
    public CacheRuntime runtime(String name) {
        CacheRuntime runtime = runtimes.get(name);
        if (ObjectUtil.isNull(runtime)) {
            throw new FrameworkException(CacheReason.CACHE_NAME_UNREGISTERED,
                    "缓存名 " + name + " 未注册——请先以 @ScorpioCacheConfig 声明或 CacheClient.register()", null);
        }
        return runtime;
    }

    /**
     * 已注册缓存名数（启动自知日志用）。
     *
     * @return 数量
     */
    public int registeredCount() {
        return runtimes.size();
    }

    private void validateScope(CacheDefinition definition) {
        if (definition.scope() == com.lvpb.scorpio.framework.cache.identity.CacheScope.UNDEFINED) {
            throw new FrameworkException(CacheReason.CACHE_CONFIG_INVALID,
                    "缓存 " + definition.name() + " scope=UNDEFINED 非法——该值仅方法注解覆盖位哨兵，"
                            + "注册定义必须为 GLOBAL/TENANT/TENANT_USER 实档", null);
        }
    }

    private void validateName(CacheDefinition definition) {
        if (StrUtil.isBlank(definition.name())
                || !CacheConstants.CACHE_NAME_PATTERN.matcher(definition.name()).matches()) {
            throw new FrameworkException(CacheReason.CACHE_CONFIG_INVALID,
                    "缓存名 " + definition.name() + " 不合法（须 [a-zA-Z0-9] 开头 2~128 位）", null);
        }
    }

    private void validateMultiTtl(CacheDefinition definition) {
        if (definition.mode() == CacheMode.MULTI
                && definition.localTtl().compareTo(definition.redisTtl()) > 0) {
            // 最坏陈旧窗口上界=localTtl——上界失控即启动拒绝（24 号 Q3 防线三）
            throw new FrameworkException(CacheReason.CACHE_CONFIG_INVALID,
                    "MULTI 缓存 " + definition.name() + " localTtl(" + definition.localTtl()
                            + ") 不得超过 redisTtl(" + definition.redisTtl() + ")", null);
        }
    }

    private CacheStore buildStore(CacheDefinition definition) {
        String structureName = CacheConstants.KEY_NAMESPACE + ":" + appCode + ":" + definition.name();
        TypedCacheCodec codec = new TypedCacheCodec(mapper, definition.valueType());
        return switch (definition.mode()) {
            case LOCAL -> new LocalCacheStore(definition);
            case REDIS -> new RedisCacheStore(redisson, structureName, codec, definition);
            case MULTI -> new MultiLevelCacheStore(redisson,
                    structureName + CacheConstants.INVALIDATION_CHANNEL_SUFFIX,
                    structureName, codec, mapper, definition);
        };
    }

    /**
     * 运行时句柄（定义 + store + 六计数——MULTI 广播/击穿互斥由切面按定义另行接入）。
     */
    public static final class CacheRuntime {

        private final CacheDefinition definition;
        private final CacheStore store;
        private final LongAdder hits = new LongAdder();
        private final LongAdder identityPenetrations = new LongAdder();
        private final LongAdder loaderMisses = new LongAdder();
        private final LongAdder puts = new LongAdder();
        private final LongAdder evictions = new LongAdder();
        private final LongAdder failures = new LongAdder();

        private CacheRuntime(CacheDefinition definition, CacheStore store) {
            this.definition = definition;
            this.store = store;
        }

        /**
         * 缓存定义。
         *
         * @return 定义
         */
        public CacheDefinition definition() {
            return definition;
        }

        /**
         * 存储通道。
         *
         * @return store
         */
        public CacheStore store() {
            return store;
        }

        /**
         * 命中计数。
         */
        public void recordHit() {
            hits.increment();
        }

        /**
         * 身份穿透计数（缺身份不缓存——与正常 miss 分列，Q4 可观测）。
         */
        public void recordIdentityPenetration() {
            identityPenetrations.increment();
        }

        /**
         * 正常未命中计数。
         */
        public void recordLoaderMiss() {
            loaderMisses.increment();
        }

        /**
         * 写入计数。
         */
        public void recordPut() {
            puts.increment();
        }

        /**
         * 失效计数。
         */
        public void recordEviction() {
            evictions.increment();
        }

        /**
         * 失败计数（锁通道异常/读写异常——fail-open 伴随计数）。
         */
        public void recordFailure() {
            failures.increment();
        }

        /**
         * 六计数快照（stats() 门面输出）。
         *
         * @return 计数当前值
         */
        public long[] counters() {
            return new long[]{hits.sum(), identityPenetrations.sum(), loaderMisses.sum(),
                    puts.sum(), evictions.sum(), failures.sum()};
        }

        /**
         * 直读便捷（计数内联由调用方决定——切面用）。
         *
         * @param key 逻辑 key
         * @return 查找结果
         */
        public CacheLookup lookup(String key) {
            return store.get(key);
        }
    }
}
