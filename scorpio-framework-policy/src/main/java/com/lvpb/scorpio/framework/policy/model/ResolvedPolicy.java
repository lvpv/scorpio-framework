package com.lvpb.scorpio.framework.policy.model;

import org.jspecify.annotations.Nullable;

/**
 * 一次请求解析出的策略。
 *
 * <p>不可变值对象——Filter 层一次解析产出、RequestPolicyContext ThreadLocal
 * 携带、五模块共读。每维度携带 {@link DimensionSource} 溯源（管理端可回答
 * "这个接口为什么被限流/为什么匿名"）。</p>
 *
 * @param auth           鉴权维度生效值
 * @param tenant         租户维度生效值
 * @param rateLimit      限流维度生效值
 * @param encrypt        加密维度生效值（建位不接线）
 * @param log            日志维度生效值（建位不接线）
 * @param rateLimitQps   限流 QPS（仅 rateLimit=ENABLE 有值——表值优先，null=无覆盖）
 * @param rateLimitBurst 限流突发桶（同上）
 * @param authSource     鉴权维度来源（DEFAULT/Override）
 * @param tenantSource   租户维度来源
 * @param rateLimitSource 限流维度来源
 * @param matchedPath    匹配到的覆盖行路径（null=无覆盖行——全默认态）
 * @param normalizedUri  归一化 URI（contextPath 已剥）
 * @author lvpb
 * @since 2026-11-27
 */
public record ResolvedPolicy(
        boolean auth,
        boolean tenant,
        boolean rateLimit,
        boolean encrypt,
        boolean log,
        @Nullable Integer rateLimitQps,
        @Nullable Integer rateLimitBurst,
        DimensionSource authSource,
        DimensionSource tenantSource,
        DimensionSource rateLimitSource,
        @Nullable String matchedPath,
        String normalizedUri) {

    /**
     * 维度来源（溯源三件套——管理端可解释"这个值从哪来"）
     */
    public enum DimensionSource {

        /**
         * 框架默认（无覆盖行或该字段 INHERIT）
         */
        DEFAULT,

        /**
         * Store 覆盖行（该字段非 INHERIT——运维已介入）
         */
        OVERRIDE
    }

    /**
     * 便捷判断：鉴权维度是否匿名放行。
     *
     * @return true 匿名（needAuth=false）
     */
    public boolean needAuth() {
        return auth;
    }

    /**
     * 便捷判断：租户维度是否跳过隔离。
     *
     * @return true 需要租户隔离
     */
    public boolean needTenant() {
        return tenant;
    }

    /**
     * 便捷判断：限流维度是否生效。
     *
     * @return true 接口级限流开启
     */
    public boolean needRateLimit() {
        return rateLimit;
    }
}