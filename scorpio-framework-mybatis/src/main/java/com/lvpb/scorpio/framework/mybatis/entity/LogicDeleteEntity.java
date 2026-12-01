package com.lvpb.scorpio.framework.mybatis.entity;

import com.baomidou.mybatisplus.annotation.TableLogic;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 墓碑逻辑删除实体基类（14 号规格 Q-M06）
 *
 * <p>三层基类第二层：+ {@code delFlag}。适用：标准业务表（生成器默认模板——
 * DDL 纪律：唯一索引一律 {@code UNIQUE(biz_key, del_flag)}）。</p>
 *
 * <p>{@code @TableLogic(value = "0", delval = "id")}——删除时把该行主键写入 delFlag
 * （Forge 实证形态，弃 Boolean deleted 方案）：</p>
 * <ul>
 *   <li>同业务键<b>可多次删除</b>：两次删除的墓碑行 delFlag 为各自主键（不同值），
 *       不撞 {@code UNIQUE(code, del_flag)}（Boolean 方案一次删除即占用业务键）；</li>
 *   <li>墓碑行<b>天然溯源</b>：delFlag 即删除时的主键，可精确定位被删行；</li>
 *   <li>insert 兜底填 0（Q-M05：防"手建表忘配 default 0 时插入行
 *       被@TableLogic 查询过滤"——插进去就查不到的隐蔽雷）。</li>
 * </ul>
 *
 * <p>边界（14 号规格）：</p>
 * <ul>
 *   <li>逃生门：@TableLogic 只改写 MP 内置方法——<b>手写 XML 天然绕过</b>，
 *       回收站/管理端查已删数据走手写通道；</li>
 *   <li>墓碑行的删除人/删除时间由墓碑审计补写拦截器补写（MP 原生逻辑删除
 *       不走填充器，{@code SET del_flag=id} 会丢 update_by/update_time）。</li>
 * </ul>
 *
 * @author lvpb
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
