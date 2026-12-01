package com.lvpb.scorpio.framework.tenant.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * tenant 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum TenantReason implements FrameworkReason {

    /** 租户已禁用 */
    TENANT_DISABLED("租户已禁用"),

    /** SCHEMA 模式本期未实现 */
    SCHEMA_MODE_NOT_SUPPORTED("SCHEMA 隔离模式本版本未实现——暂请使用 FIELD 或 DATABASE"),

    /** DATABASE 模式缺少 datasource 模块 */
    DATASOURCE_MODULE_REQUIRED("DATABASE 隔离模式需要补引 scorpio-framework-datasource 模块"),

    /** DATABASE 模式缺少 TenantProvider */
    TENANT_PROVIDER_REQUIRED("DATABASE 隔离模式需要注册 TenantProvider Bean（业务侧租户元数据查询）"),

    /** 租户库路由失败 */
    TENANT_ROUTING_FAILED("租户数据源路由失败");

    /** 可读说明 */
    private final String message;

    /**
     * @param message 可读说明
     */
    TenantReason(String message) {
        this.message = message;
    }

    /**
     * @return 模块短名
     */
    @Override
    public String module() {
        return "tenant";
    }

    /**
     * @return 稳定原因名
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * @return 可读说明
     */
    @Override
    public String message() {
        return message;
    }
}
