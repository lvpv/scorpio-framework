package com.lvpb.scorpio.example.genericmybatis;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.lvpb.scorpio.framework.mybatis.entity.LogicDeleteEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 业务侧示例实体（在示例工程，不在 framework jar）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("demo_order")
public class DemoOrder extends LogicDeleteEntity {

    /** 主键（雪花 ASSIGN_ID） */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 订单标题 */
    private String title;
}
