package com.lvpb.scorpio.framework.tenant.event;

/**
 * 租户已启用（禁用窗口结束——模式变更 SOP 第⑥步）。
 *
 * @author lvpb
 */
public class TenantEnabledEvent extends TenantLifecycleEvent {

    /**
     * 构造。
     *
     * @param source   事件源
     * @param tenantId 租户 ID
     */
    public TenantEnabledEvent(Object source, Long tenantId) {
        super(source, tenantId);
    }
}
