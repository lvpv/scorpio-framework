package com.lvpb.scorpio.framework.tenant.enums;

/**
 * 租户状态（status 运行时防线的判定值）
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum TenantStatus {

    /**
     * 启用（正常服务）
     */
    ENABLED,

    /**
     * 禁用（欠费停用/违规封禁/模式变更窗口——请求被 TENANT_DISABLED 拒绝）
     */
    DISABLED
}
