package com.lvpb.scorpio.framework.tenant.spi;

/**
 * 租户库连接配置（DATABASE 模式路由必需）
 *
 * <p>dsKey 约定默认 {@code "tenant_" + tenantId}；一库多租户场景由业务
 * Provider 返回相同 dsKey 实现（多租户映射到同一物理库）。</p>
 *
 * @param dsKey 数据源 key（Registrar 注册时的名——非 null）
 * @param url   JDBC URL（非 null）
 * @param username 用户名
 * @param password 密码
 * @param driverClass 驱动类名（动态驱动场景）
 *
 * @author lvpb
 * @since 2026-12-02
 */
public record TenantDatasourceConfig(
        String dsKey,
        String url,
        String username,
        String password,
        String driverClass) {
}
