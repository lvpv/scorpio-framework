package com.lvpb.scorpio.framework.tenant.event;

import org.springframework.context.ApplicationEvent;

/**
 * 租户生命周期事件基类（16 号规格 Q-T07①）
 *
 * <p>四事件（Created/Deleted/Enabled/Disabled）走 <b>Spring 容器事件</b>——
 * 进程内同步管理动作（开通失败要立刻回滚的语义）；业务要广播领域事件给外部系统，
 * 自行在订阅者里转发 core EventBus（两事件体系分工声明）。</p>
 *
 * @author lvpb
 */
public abstract class TenantLifecycleEvent extends ApplicationEvent {

    /**
     * 租户 ID
     */
    private final Long tenantId;

    /**
     * 构造。
     *
     * @param source   事件源（TenantProvisionService）
     * @param tenantId 租户 ID（非 null）
     */
    protected TenantLifecycleEvent(Object source, Long tenantId) {
        super(source);
        this.tenantId = tenantId;
    }

    /**
     * 租户 ID。
     *
     * @return 租户 ID
     */
    public Long getTenantId() {
        return tenantId;
    }
}
