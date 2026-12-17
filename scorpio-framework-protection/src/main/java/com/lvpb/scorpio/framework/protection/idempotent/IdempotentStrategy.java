package com.lvpb.scorpio.framework.protection.idempotent;

/**
 * 幂等策略（三档拦截姿态）
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum IdempotentStrategy {

    /**
     * 短窗防重：执行中互斥 + 成功后 window 执行标记，窗口内重复拒 429（防双击）
     */
    STRICT,

    /**
     * 结果回放（默认）：重复请求回放首次成功结果；失败不缓存不回放
     */
    RETURN_CACHE,

    /**
     * Token 前置：提交时原子消费 Token，消费失败 400；成功委托 RETURN_CACHE
     */
    TOKEN_REQUIRED
}