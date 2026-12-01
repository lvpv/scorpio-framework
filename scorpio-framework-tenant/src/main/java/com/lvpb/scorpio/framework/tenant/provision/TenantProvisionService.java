package com.lvpb.scorpio.framework.tenant.provision;

import com.lvpb.scorpio.framework.tenant.spi.TenantInfo;

/**
 * 租户开通门面（16 号规格 Q-T07③——机制编排+事件发布封装）
 *
 * <p>管理端（平台业务）一行调用；platform_tenant 表的 CRUD/界面/流程编排归业务，
 * 本门面只做机制动作与广播。与 datasource 的 Registrar 门面同构。</p>
 *
 * <p><b>模式变更 SOP</b>（16 号 Q-T07 附录）：disable → 备份 → 目标形态就绪 →
 * 业务搬迁 → 改列+evict → enable——禁用窗口即原子性与失败安全态，
 * 数据搬迁工具归平台业务（生成器域可低成本实现）。</p>
 *
 * @author lvpb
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
     * 启用：发 EnabledEvent（模式变更 SOP 第⑥步）。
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
