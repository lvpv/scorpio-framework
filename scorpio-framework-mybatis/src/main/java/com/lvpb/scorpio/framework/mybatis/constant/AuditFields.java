package com.lvpb.scorpio.framework.mybatis.constant;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 审计填充使用的属性名。改名时必须同时改实体字段和列。
 *
 * <p>{@code tenantId} 按属性名填充：实体没有该字段则跳过；值来自租户上下文，没有则不填。</p>
 *
 * @author lvpb
 * @since 2026-11-27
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
     * 租户 ID。插入时从租户上下文取值；没有上下文或实体没有该字段则跳过。
     */
    public static final String TENANT_ID = "tenantId";
}
