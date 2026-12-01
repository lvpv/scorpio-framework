package com.lvpb.scorpio.framework.protection.key;

/**
 * 防护域身份隔离档（25 号 Q3——幂等 key 身份段，独立枚举）
 *
 * <p><b>独立于 cache 的 CacheScope</b>（评审 P2 决议）：org 档/UNDEFINED 哨兵
 * 不污染幂等概念——幂等的语义主体是"这个用户这个操作"（防双击），与用户当前
 * 所在组织无关（切组织后同参重复提交仍应被拦）。</p>
 *
 * <p>身份缺失 → 穿透（不防护不降级共享——fail-safe：幂等 key 撞租户比放行
 * 重复提交更危险？——反之，降级共享=跨租户串台拦截，穿透=防护失效仅此请求）。
 * 穿透永远指安全方向（与 cache Q4 同族语义）。</p>
 *
 * @author lvpb
 */
public enum ProtectionScope {

    /**
     * 全局共享（身份段 "global"——后台任务/系统级操作）
     */
    GLOBAL,

    /**
     * 租户内共享（身份段 t:{tenantId}——租户级批量操作幂等）
     */
    TENANT,

    /**
     * 用户独享（身份段 t:{tenantId}:u:{userId}——默认档：防双击的语义主体）
     */
    TENANT_USER
}
