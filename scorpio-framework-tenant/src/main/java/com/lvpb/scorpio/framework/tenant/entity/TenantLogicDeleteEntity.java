package com.lvpb.scorpio.framework.tenant.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.lvpb.scorpio.framework.mybatis.entity.LogicDeleteEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 租户墓碑实体基类——审计 + 墓碑 + 租户（16 号规格 Q-T03 四层全量）
 *
 * <p>适用：标准租户业务表（订单/商品等——隔离 + 可删除 + 审计三属性全要）。
 * 继承链从左向右读即特性叠加清单（旧平台同款命名，团队既有心智）。</p>
 *
 * @author lvpb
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
