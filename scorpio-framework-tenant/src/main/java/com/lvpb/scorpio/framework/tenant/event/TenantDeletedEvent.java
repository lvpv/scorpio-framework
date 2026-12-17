package com.lvpb.scorpio.framework.tenant.event;

/**
 * 租户已删除（框架不删库——归档/清理由订阅者决定）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class TenantDeletedEvent extends TenantLifecycleEvent {

    /**
     * 构造。
     *
     * @param source   事件源
     * @param tenantId 租户 ID
     */
    public TenantDeletedEvent(Object source, Long tenantId) {
        super(source, tenantId);
    }
}
