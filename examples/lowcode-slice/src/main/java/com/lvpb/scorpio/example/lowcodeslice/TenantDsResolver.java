package com.lvpb.scorpio.example.lowcodeslice;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 平台侧租户→数据源 key 解析（L1 只提供切库原语，路由策略由平台 SPI 实现）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@FunctionalInterface
public interface TenantDsResolver {

    /**
     * 将租户标识解析为 dynamic-ds 注册的数据源 key。
     *
     * @param tenantKey 租户标识，可为 null
     * @return 数据源 key；无法解析时返回 null（调用方回落 primary）
     */
    @Nullable
    String resolve(@Nullable String tenantKey);
}
