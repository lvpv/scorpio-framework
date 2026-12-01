package com.lvpb.scorpio.example.generictenant;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lvpb.scorpio.framework.tenant.entity.TenantLogicDeleteEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 业务侧租户工单（示例表，不在 framework jar）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("demo_ticket")
public class DemoTicket extends TenantLogicDeleteEntity {

    /** 主键 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 标题 */
    private String title;
}
