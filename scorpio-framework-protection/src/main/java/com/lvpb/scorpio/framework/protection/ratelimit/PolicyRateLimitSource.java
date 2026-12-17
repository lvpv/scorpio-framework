package com.lvpb.scorpio.framework.protection.ratelimit;

import org.jspecify.annotations.Nullable;

/**
 * 从当前请求策略读取限流额度。
 *
 * <p><b>可让渡协作点</b>（非 SPI——主要消费者是框架自身，业务可 Bean 覆盖）：
 * policy 在场时由 protection 装配嵌套条件配置提供默认实现（读
 * {@code RequestPolicyContext}）；policy 缺席时无 Bean——切面判 null 走注解
 * 参数原语义。</p>
 *
 * 桶键 digest 不含表值
 * 。{@code rateLimitBurst}
 * 暂不消费（burst 待 RateLimitService 令牌桶化接入）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@FunctionalInterface
public interface PolicyRateLimitSource {

    /**
     * 当前请求 policy 上下文的接口级限流 QPS（rateLimit=ENABLE 覆盖行携带值）。
     *
     * @return QPS；null=无 policy 上下文/限流维度未 ENABLE/未携带值（注解参数原语义）
     */
    @Nullable
    Integer currentQps();
}