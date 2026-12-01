package com.lvpb.scorpio.framework.trans.cache;

/**
 * 翻译缓存键（33 号 Q5——租户锚内建不靠调用方拼）。
 *
 * <p><b>租户语义</b>（评审 P1-5 统一后）：tenantId=null = <b>无租户上下文
 * 穿透态</b>——两实现一致不缓存（CacheClientTransCache 走受管通道 TENANT 档
 * fail-safe 穿透；InProcessTransCache keyOf 返回 null 直接 miss）。
 * 「宁可不缓存不可串数据」——穿透永远指安全方向。</p>
 *
 * @param tenantId    租户（null=穿透态不缓存）
 * @param providerKey Provider 键（"dict" / DisplayNameProvider.type）
 * @param type        字典类型（字典场景 dictType；展示名场景空串）
 * @param value       待翻译值
 * @author lvpb
 */
public record TransCacheKey(
        @org.jspecify.annotations.Nullable Long tenantId,
        String providerKey,
        String type,
        String value) {

    /**
     * 字典场景的 provider 键（区分展示名场景的 type 值）。
     */
    public static final String PROVIDER_DICT = "dict";

    /**
     * 字典场景便捷构造。
     *
     * @param tenantId 租户（可空）
     * @param dictType 字典类型
     * @param value    值
     * @return 键
     */
    public static TransCacheKey ofDict(@org.jspecify.annotations.Nullable Long tenantId,
                                       String dictType, String value) {
        return new TransCacheKey(tenantId, PROVIDER_DICT, dictType, value);
    }

    /**
     * 展示名场景便捷构造。
     *
     * @param tenantId 租户（可空）
     * @param type     DisplayNameProvider.type
     * @param value    主键值
     * @return 键
     */
    public static TransCacheKey ofName(@org.jspecify.annotations.Nullable Long tenantId,
                                       String type, String value) {
        return new TransCacheKey(tenantId, type, "", value);
    }
}
