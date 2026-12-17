package com.lvpb.scorpio.framework.mybatis.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 带逻辑删除的实体基类。{@code delFlag} 为 0 表示有效，删除时写成该行主键，这样同一业务键可以删多次。
 *
 * <p>唯一索引应包含 {@code del_flag}。手写 SQL 不会自动加上删除条件。
 * 删除人和删除时间由 {@link com.lvpb.scorpio.framework.mybatis.interceptor.LogicDeleteAuditInnerInterceptor} 补写。
 * 插入时若 {@code delFlag} 为空，填充器写 0，避免查询条件 {@code del_flag = 0} 把新行滤掉。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Data
@EqualsAndHashCode(callSuper = false)
public abstract class LogicDeleteEntity extends BaseEntity {

    /**
     * 墓碑标志：0=正常，删除后写该行主键（delval="id"）
     */
    @TableLogic(value = "0", delval = "id")
    private Long delFlag;
}
