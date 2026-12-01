package com.lvpb.scorpio.framework.mybatis.constant;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 审计填充字段名常量（14 号规格 Q-M05）
 *
 * <p>填充器（{@code strictInsertFill/strictUpdateFill}）与实体基类
 * {@code BaseEntity}/{@code LogicDeleteEntity}（及 F3 的 {@code TenantBaseEntity}）
 * 之间的字段名契约——名字即接口，改名时必须同步实体字段与 DDL 列。</p>
 *
 * <p>tenantId 在 F2 阶段即按字段名约定填充（strict 对无该字段的实体天然
 * no-op）：引入 tenant 模块（F3）后 TenantBaseEntity 子类自动获得填充，
 * mybatis 侧零改动。</p>
 *
 * @author lvpb
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuditFields {

    /**
     * 创建时间（BaseEntity.createTime，@TableField(fill=INSERT)）
     */
    public static final String CREATE_TIME = "createTime";

    /**
     * 创建人（BaseEntity.createBy，INSERT 填充；ExecutionIdentity 链取值）
     */
    public static final String CREATE_BY = "createBy";

    /**
     * 更新时间（BaseEntity.updateTime，INSERT+UPDATE 填充）
     */
    public static final String UPDATE_TIME = "updateTime";

    /**
     * 更新人（BaseEntity.updateBy，INSERT+UPDATE 填充）
     */
    public static final String UPDATE_BY = "updateBy";

    /**
     * 墓碑标志（LogicDeleteEntity.delFlag，INSERT 兜底填 0）
     */
    public static final String DEL_FLAG = "delFlag";

    /**
     * 租户 ID（F3 TenantBaseEntity.tenantId，INSERT 填充：TenantContext 取值，
     * 无值跳过——不硬编码平台租户 ID，默认模式由 tenant 模块写入上下文）
     */
    public static final String TENANT_ID = "tenantId";
}
