package com.lvpb.scorpio.framework.protection.ratelimit;

import org.jspecify.annotations.Nullable;

/**
 * 策略限流取值器（26 号消费端接线——protection 对 policy 的唯一消费面）
 *
 * <p><b>可让渡协作点</b>（非 SPI——主要消费者是框架自身，业务可 Bean 覆盖）：
 * policy 在场时由 protection 装配嵌套条件配置提供默认实现（读
 * {@code RequestPolicyContext}）；policy 缺席时无 Bean——切面判 null 走注解
 * 参数原语义（26 号 Q5：policy 是增强非前置，@RateLimit 独立运行）。</p>
 *
 * <p><b>Q-D 裁决语义</b>：表值 QPS 优先于注解（DB 是运维可调面、注解是开发
 * 初始默认）——切面仅用表值覆盖 permits/window 两参数；方法无 @RateLimit
 * 注解时不无中生有（切点 @annotation 天然保证）。桶键 digest 不含表值
 * （forge 坑⑨：运维改 QPS 不重置桶，老桶 expire 过渡）。{@code rateLimitBurst}
 * 暂不消费（26 号 Q5 规格仅点名 QPS；burst 待 RateLimitService 令牌桶化接入）。</p>
 *
 * @author lvpb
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
