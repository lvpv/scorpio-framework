package com.lvpb.scorpio.framework.cache.client;

/**
 * 缓存运行计数快照（24 号 Q4/Q8——六计数，身份穿透与正常未命中分列）
 *
 * <p>计数为<b>实例本地</b>（LongAdder 累加快照）——多实例聚合归业务管理端；
 * forge ManagedCacheView 同款边界。空缺字段为规模预留。</p>
 *
 * @param hits                 命中数
 * @param identityPenetrations 身份穿透数（缺身份不缓存——与正常 miss 分列排障）
 * @param loaderMisses         正常未命中数（miss 后执行 loader）
 * @param puts                 写入数
 * @param evictions            失效数
 * @param failures             失败数（锁通道/读写异常——fail-open 伴随计数）
 * @author lvpb
 */
public record CacheStats(
        long hits,
        long identityPenetrations,
        long loaderMisses,
        long puts,
        long evictions,
        long failures) {
}
