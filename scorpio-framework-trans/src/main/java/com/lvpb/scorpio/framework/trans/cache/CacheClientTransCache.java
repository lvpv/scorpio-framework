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

/**
 * 受管通道翻译缓存（33 号 Q5——CacheClient 在场时的实现）。
 *
 * <p><b>注册定义</b>：构造期编程 register——{@code scorpio:trans:label}，
 * TENANT 身份档（缓存 key 自动带租户锚——多租户字典天然隔离）+ MULTI
 * 模式（L1 本地+L2 Redis 两级——字典标签读多写少 L1 收益大；clearAll
 * 自动 Pub/Sub 广播多实例全失效）。TENANT 档缺租户上下文时 fail-safe
 * 穿透（与 TransCacheKey.tenantId=null 全局档语义一致）。</p>
 *
 * <p><b>cacheNull=false</b>：未知值不占缓存位——字典新增值立即可见
 * （无需等 TTL；DictChangedEvent 整清是主失效路径，TTL 只兜底）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class CacheClientTransCache implements TransCache {

    private final CacheClient cacheClient;

    /**
     * 构造注入（注册定义幂等——同名同字段全等放行）。
     *
     * @param cacheClient 缓存客户端
     * @param properties  配置面（cache-ttl）
     */
    public CacheClientTransCache(CacheClient cacheClient, ScorpioTransProperties properties) {
        this.cacheClient = cacheClient;
        Duration ttl = properties.getCacheTtl();
        cacheClient.register(CacheDefinition.of(
                TransConstants.CACHE_NAME_LABEL,
                CacheScope.TENANT,
                CacheMode.MULTI,
                String.class,
                ttl,
                ttl,
                10_000L,
                false,
                Duration.ofSeconds(30),
                true));
        log.info("[scorpio][trans] 翻译缓存走 cache 受管通道（TENANT 档+MULTI 两级+TTL {}）", ttl);
    }

    @Override
    public @Nullable String get(TransCacheKey key) {
        return cacheClient.get(TransConstants.CACHE_NAME_LABEL, keyOf(key), String.class);
    }

    @Override
    public void put(TransCacheKey key, String label) {
        cacheClient.put(TransConstants.CACHE_NAME_LABEL, keyOf(key), label);
    }

    @Override
    public void clearAll() {
        cacheClient.clear(TransConstants.CACHE_NAME_LABEL);
    }

    private String keyOf(TransCacheKey key) {
        // 租户段由受管通道 TENANT 档自动拼接——此处只拼业务段
        return key.providerKey() + ":" + key.type() + ":" + key.value();
    }
}
