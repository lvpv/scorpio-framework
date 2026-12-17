package com.lvpb.scorpio.framework.mybatis.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;
import org.jspecify.annotations.Nullable;

/**
 * 审计字段基类：创建/更新时间和创建/更新人。不含主键，也不含逻辑删除标记。
 *
 * <p>主键形态不统一，由具体实体声明。部门等业务字段也不放在这里。
 * {@code createBy}/{@code updateBy} 为 Long，与执行身份的用户 ID 一致；没有身份时为 null，不写 0。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
public abstract class BaseEntity implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 创建时间（插入自动填充；业务显式值优先——strict 语义）
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 创建人。插入时自动填充：actorUserId，否则 serviceUserId；没有身份时为 null，不写 0。
     */
    @Nullable
    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    /**
     * 更新时间（插入与更新均自动填充）
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 更新人（插入与更新均自动填充；无身份时为 null，同 createBy 语义）
     */
    @Nullable
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;
}
