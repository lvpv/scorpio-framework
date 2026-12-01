package com.lvpb.scorpio.framework.tenant.event;

/**
 * 租户已禁用（status 防线即时生效——模式变更 SOP 第①步的原子窗口）。
 *
 * @author lvpb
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
