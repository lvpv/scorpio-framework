package com.lvpb.scorpio.framework.tenant.event;

/**
 * 租户已禁用。Filter 读到禁用状态后拒绝访问，直到再次启用。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class TenantDisabledEvent extends TenantLifecycleEvent {

    /**
     * 构造。
     *
     * @param source   事件源
     * @param tenantId 租户 ID
     */
    public TenantDisabledEvent(Object source, Long tenantId) {
        super(source, tenantId);
    }
}
