package com.lvpb.scorpio.framework.policy.model;

/**
 * 策略维度（五维度，评审修正后不含脱敏）
 *
 * <p>ENCRYPT/LOG 本轮建位不接线——接线归 crypto/log 模块将来消费
 * （建位成本为零、避免将来返工加字段）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum PolicyDimension {

    /**
     * 鉴权开关（auth 消费——needAuth=false 匿名放行）
     */
    AUTH,

    /**
     * 租户隔离开关（tenant 消费——needTenant=false 跳过租户拦截）
     */
    TENANT,

    /**
     * 限流（protection 消费——QPS/Burst 接口级参数，表值优先于注解）
     */
    RATE_LIMIT,

    /**
     * 加密开关（建位不接线——归 crypto 将来消费）
     */
    ENCRYPT,

    /**
     * 日志开关（建位不接线——归 log 将来消费）
     */
    LOG
}