package com.lvpb.scorpio.framework.cache.identity;

import org.jspecify.annotations.Nullable;

/**
 * 缓存身份三元组（24 号 Q4-Ext——与 forge 完全同构：tenantId/userId/orgId）
 *
 * <p><b>场景</b>：用户可加入多租户（core tenantId=当前激活租户、tenantIds=归属集合）、
 * 租户内可属多组织（orgIds=归属集合、activeOrgId=当前激活组织）——缓存身份取
 * <b>当前激活态</b>（tenantId+userId+activeOrgId），四档 scope 由此派生。</p>
 *
 * <p>不可变值对象；字段可空（后台任务/无上下文场景），消费方按 scope 判缺失。
 * {@link #GLOBAL_IDENTITY} 为全局档专用常量（不携带身份材料）。</p>
 *
 * @param tenantId 租户 ID（可空——TENANT 系各档缺失即穿透）
 * @param userId   用户 ID（可空——TENANT_USER 系各档缺失即穿透）
 * @param orgId    激活组织 ID（可空——TENANT_USER_ORG 档缺失即穿透；Q4-Ext）
 * @author lvpb
 */
public record CacheIdentity(@Nullable Long tenantId, @Nullable Long userId, @Nullable Long orgId) {

    /**
     * 全局档专用身份常量（GLOBAL scope 不取身份材料——统一传递避免 null 语义歧义）
     */
    public static final CacheIdentity GLOBAL_IDENTITY = new CacheIdentity(null, null, null);
}
