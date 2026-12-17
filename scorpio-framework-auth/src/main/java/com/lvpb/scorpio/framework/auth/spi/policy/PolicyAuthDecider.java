package com.lvpb.scorpio.framework.auth.spi.policy;

/**
 * 策略鉴权判读（policy 增强：skipAuth=true 则全局登录校验放行）。
 *
 * <p>policy 缺席时无 Bean，鉴权保持原语义。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@FunctionalInterface
public interface PolicyAuthDecider {

    /**
     * @return true 跳过登录校验（如 AUTH=DISABLE）
     */
    boolean skipAuth();
}
