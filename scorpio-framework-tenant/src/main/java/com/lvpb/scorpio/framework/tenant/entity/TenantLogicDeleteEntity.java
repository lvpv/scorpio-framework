package com.lvpb.scorpio.framework.tenant.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.lvpb.scorpio.framework.mybatis.entity.LogicDeleteEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 带逻辑删除的租户实体基类。
 *
 * <p>在逻辑删除实体上增加租户 ID。用于既要租户隔离、又要逻辑删除和审计字段的业务表。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
public abstract class TenantLogicDeleteEntity extends LogicDeleteEntity {

    /**
     * 租户 ID（同 {@link TenantEntity}——继承本基类即参与 FIELD 行级改写）
     */
    @TableField(fill = FieldFill.INSERT)
    private Long tenantId;
}
