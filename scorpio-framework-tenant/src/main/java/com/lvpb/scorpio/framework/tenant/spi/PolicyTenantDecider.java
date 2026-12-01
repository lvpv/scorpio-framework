package com.lvpb.scorpio.framework.tenant.spi;

import org.jspecify.annotations.Nullable;

/**
 * 策略租户判读器（26 号消费端接线——tenant 对 policy 的唯一消费面）
 *
 * <p><b>可让渡协作点</b>（非 SPI——主要消费者是框架自身，业务可 Bean 覆盖）：
 * policy 在场时由 tenant 装配嵌套条件配置提供默认实现（读
 * {@code RequestPolicyContext}）；policy 缺席时无 Bean——行级处理器判 null
 * 走原租户语义（26 号 Q9：policy 是增强非前置）。</p>
 *
 * <p><b>消费语义</b>（26 号 Q-C 裁决）：needTenant=false 只跳"必需租户"强制
 * 校验——接线点在 {@code ScorpioTenantLineHandler.ignoreTable}（双严格度唯一
 * 裁决点——16 号 Q-T08③ 单一判定点纪律）；<b>保留透传解析</b>（TenantWebFilter
 * 不动：请求携带租户照常解析照常隔离）；有租户上下文时照常隔离不受影响。</p>
 *
 * @author lvpb
 */
@FunctionalInterface
public interface PolicyTenantDecider {

    /**
     * 当前请求 policy 上下文的租户维度需要租户隔离。
     *
     * @return true=需要隔离；false=needTenant=false；null=无 policy 上下文
     *         （policy 未部署/非 web 边界/Filter 降级——消费方判 null 原语义）
     */
    @Nullable
    Boolean needTenant();
}
