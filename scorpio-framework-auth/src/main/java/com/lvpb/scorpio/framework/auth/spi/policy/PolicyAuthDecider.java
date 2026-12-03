package com.lvpb.scorpio.framework.auth.spi.policy;

/**
 * 策略鉴权判读器（26 号消费端接线——auth 对 policy 的唯一消费面）
 *
 * <p><b>可让渡协作点</b>（非 SPI——主要消费者是框架自身，业务可 Bean 覆盖
 * 换实现）：policy 在场时由 auth 装配嵌套条件配置提供默认实现（读
 * {@code RequestPolicyContext}）；policy 缺席时无 Bean——SaInterceptor 判
 * null 走原鉴权语义（26 号 Q9：policy 是增强非前置）。</p>
 *
 * <p><b>语义序</b>（26 号 Q-B 裁决）：白名单命中 &gt; context needAuth=false
 * &gt; 默认拦截——白名单经 SaRouter.notMatch 天然先行（不进 check），本判读器
 * 只在 check 内生效；needAuth=true 不收紧不放松（默认向原语义）。</p>
 *
 * @author lvpb
 */
@FunctionalInterface
public interface PolicyAuthDecider {

    /**
     * 当前请求是否跳过鉴权（policy 维度 AUTH=DISABLE）。
     *
     * @return true 跳过（needAuth=false）；false 无 policy 上下文或需要鉴权
     */
    boolean skipAuth();
}
