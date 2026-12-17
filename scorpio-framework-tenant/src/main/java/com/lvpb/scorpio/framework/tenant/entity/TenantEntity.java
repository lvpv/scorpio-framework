package com.lvpb.scorpio.framework.tenant.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.lvpb.scorpio.framework.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户实体基类：审计字段加租户 ID，不含逻辑删除。
 *
 * <p>继承 {@code BaseEntity} 并增加 {@code tenantId}。用于要租户隔离、不要逻辑删除的表，
 * 例如租户流水、审计日志和只追加的租户表。</p>
 *
 * <p>需要逻辑删除时继承 {@link TenantLogicDeleteEntity}。租户与逻辑删除分开继承。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
@EqualsAndHashCode(callSuper = false)
public abstract class TenantEntity extends BaseEntity {

    /**
     * 租户 ID（TenantContext 自动填充——mybatis 填充器按字段名约定，零改动）；
     * FIELD 模式下行级改写按此列过滤（继承判定法：继承本基类即参与改写）
     */
    @TableField(fill = FieldFill.INSERT)
    private Long tenantId;
}
