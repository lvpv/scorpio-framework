package com.lvpb.scorpio.framework.tenant.provision;

import com.lvpb.scorpio.framework.tenant.spi.TenantInfo;

/**
 * 租户开通门面：编排建库、注册、迁移，并发布生命周期事件。
 *
 * <p>管理端调用本接口。租户资料的增删改和界面归业务。</p>
 *
 * <p>切换隔离模式时先 {@link #disable(Long)}，完成备份和数据搬迁后再 {@link #enable(Long)}。
 * 禁用期间是失败安全窗口。数据搬迁由业务完成。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface TenantProvisionService {

    /**
     * 开通：按租户模式分支（DATABASE→建库+注册+显式迁移；FIELD→零操作）→ 发 CreatedEvent。
     *
     * @param tenantInfo 租户信息（业务已持久化；isolationMode 为空走全局默认）
     */
    void provision(TenantInfo tenantInfo);

    /**
     * 禁用：发 DisabledEvent（status 持久化归业务——本方法只广播；防线在 Filter 读 status）。
     *
     * @param tenantId 租户 ID
     */
    void disable(Long tenantId);

    /**
     * 启用：发布 EnabledEvent，结束禁用窗口。
     *
     * @param tenantId 租户 ID
     */
    void enable(Long tenantId);

    /**
     * 删除：发 DeletedEvent——<b>框架不删库</b>（归档/清理由订阅者决定，
     * 误删生产库的代价远大于归档存储成本——fail-safe 取舍）。
     *
     * @param tenantId 租户 ID
     */
    void delete(Long tenantId);
}
