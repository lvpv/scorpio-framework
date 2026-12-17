package com.lvpb.scorpio.framework.tenant.spi;

import com.lvpb.scorpio.framework.tenant.enums.TenantIsolationMode;
import com.lvpb.scorpio.framework.tenant.enums.TenantStatus;
import org.jspecify.annotations.Nullable;

/**
 * 租户元数据
 *
 * <p>业务租户表的一行投影——isolationMode 可空即"跟随全局默认"（覆盖的表达）；
 * status 驱动运行时防线（禁用抛 TENANT_DISABLED）。</p>
 *
 * @param tenantId       租户 ID（非 null）
 * @param isolationMode  隔离模式覆盖声明（可空——空=跟随 yml 全局默认）
 * @param status         租户状态（可空——空视为启用；约定 1/0）
 *
 * @author lvpb
 * @since 2026-12-02
 */
public record TenantInfo(
        Long tenantId,
        @Nullable TenantIsolationMode isolationMode,
        @Nullable TenantStatus status) {

    /**
     * 便捷工厂（跟随全局默认 + 启用态）。
     *
     * @param tenantId 租户 ID
     * @return 租户信息
     */
    public static TenantInfo of(Long tenantId) {
        return new TenantInfo(tenantId, null, TenantStatus.ENABLED);
    }

    /**
     * 是否禁用（null 视为启用——元数据缺省不拦截）。
     *
     * @return true 表示已禁用
     */
    public boolean isDisabled() {
        return status == TenantStatus.DISABLED;
    }
}
