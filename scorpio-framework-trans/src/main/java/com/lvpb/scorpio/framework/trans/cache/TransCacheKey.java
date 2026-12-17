package com.lvpb.scorpio.framework.trans.cache;

import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 翻译缓存键。{@code tenantId == null} 走 GLOBAL 段，不得写成租户 1。
 *
 * @param tenantId    租户；null 表示无租户
 * @param providerKey 字典为 {@link #PROVIDER_DICT}，展示名为其 type
 * @param type        字典类型；展示名场景为空串
 * @param value       待翻译值
 * @author lvpb
 * @since 2026-12-02
 */
public record TransCacheKey(
        @Nullable Long tenantId,
        String providerKey,
        String type,
        String value) {

    /**
     * 字典缓存的 provider 键
     */
    public static final String PROVIDER_DICT = "dict";

    /**
     * @param tenantId 租户，可为 null
     * @param dictType 字典类型
     * @param value    字典值
     * @return 字典键
     */
    public static TransCacheKey ofDict(@Nullable Long tenantId, String dictType, String value) {
        return new TransCacheKey(tenantId, PROVIDER_DICT, dictType, value);
    }

    /**
     * @param tenantId 租户，可为 null
     * @param type     展示名类型
     * @param value    主键
     * @return 展示名键
     */
    public static TransCacheKey ofName(@Nullable Long tenantId, String type, String value) {
        return new TransCacheKey(tenantId, type, "", value);
    }

    /**
     * @param tenantId 租户；null 得到 {@code global}
     * @return 租户段
     */
    public static String tenantSegment(@Nullable Long tenantId) {
        if (Objects.isNull(tenantId)) {
            return TransConstants.TENANT_GLOBAL;
        }
        return TransConstants.TENANT_KEY_PREFIX + tenantId;
    }

    /**
     * @param key 缓存键
     * @return 字典或展示名缓存名
     */
    public static String cacheNameOf(TransCacheKey key) {
        if (PROVIDER_DICT.equals(key.providerKey())) {
            return TransConstants.CACHE_NAME_DICT;
        }
        return TransConstants.CACHE_NAME_NAME;
    }

    /**
     * 业务键。无租户为 {@code global:type:value}，有租户为 {@code t:{id}:type:value}。
     *
     * @param key 缓存键
     * @return 业务键
     */
    public static String businessKey(TransCacheKey key) {
        String type = PROVIDER_DICT.equals(key.providerKey()) ? key.type() : key.providerKey();
        return tenantSegment(key.tenantId()) + ":" + type + ":" + key.value();
    }
}
