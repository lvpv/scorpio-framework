package com.lvpb.scorpio.framework.tenant.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.lvpb.scorpio.framework.mybatis.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户实体基类——纯审计 + 租户（16 号规格 Q-T03，14 号 v1.2 四层翻案）
 *
 * <p>四层组合第一租户层：{@code BaseEntity(纯审计) + tenantId}。适用：
 * <b>要租户隔离、不要墓碑</b>的表——租户流水/审计日志/append-only 租户表。</p>
 *
 * <p>需要墓碑的标准租户业务表继承 {@link TenantLogicDeleteEntity}。
 * 翻案理由（14 号 v1.2）：租户与墓碑是独立维度（Q-M04 同构论证）——
 * 三层耦合（TenantBaseEntity extends LogicDeleteEntity）下此类表无基类可继承。</p>
 *
 * @author lvpb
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
