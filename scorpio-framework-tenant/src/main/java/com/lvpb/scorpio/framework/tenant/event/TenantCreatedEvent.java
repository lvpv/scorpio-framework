package com.lvpb.scorpio.framework.tenant.event;

/**
 * 租户已开通（机制动作完成：DATABASE 型含建库/注册/迁移）——业务初始化扩展点（管理员账号/默认数据/配额/通知）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class TenantCreatedEvent extends TenantLifecycleEvent {

    /**
     * 构造。
     *
     * @param source   事件源
     * @param tenantId 租户 ID
     */
    public TenantCreatedEvent(Object source, Long tenantId) {
        super(source, tenantId);
    }
}
