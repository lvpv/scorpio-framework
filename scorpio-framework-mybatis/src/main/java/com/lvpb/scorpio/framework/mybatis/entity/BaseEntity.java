package com.lvpb.scorpio.framework.mybatis.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;
import org.jspecify.annotations.Nullable;

/**
 * 纯审计实体基类（14 号规格 Q-M04）
 *
 * <p>三层基类第一层：审计四件套 + Serializable。适用：**要审计、不要墓碑**的表——
 * 操作日志/审计流水（append-only 永不删）、三方系统对接表（schema 三方定无 del_flag 列）。</p>
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li><b>id 不进基类</b>（Forge/yudao/ruoyi 三参考一致）：主键形态各异（自增/雪花/联合/
 *       String），标准表由代码生成器生成 {@code Long id + @TableId(ASSIGN_ID)}（F6-id
 *       雪花默认能力消费点），特殊表自建实体；</li>
 *   <li><b>createDept 不进基类</b>：部门是业务身份非审计四件套，且为 F4 datapermission
 *       行级权限锚点——其模块讨论时回访（加层或业务字段）；</li>
 *   <li><b>createBy/updateBy 为 Long</b>：与 core ExecutionIdentity 的
 *       actorUserId/serviceUserId（Long）天然对齐，零转换损耗；无身份填 null——
 *       不编造"0 号系统用户"（0 与"未记录"混淆）；</li>
 *   <li>字段命名 createBy/updateBy 对齐 Forge/ruoyi 线（DDL 列 create_by/update_by）。</li>
 * </ul>
 *
 * <p>词汇表（12 号基线补充）：表映射实体类名不带后缀（{@code Order extends BaseEntity}）。</p>
 *
 * @author lvpb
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
     * 创建人（插入自动填充；取值链 actorUserId → serviceUserId → null，Q-M05 单一权威源）。
     * 无身份时为 null——不编造“0 号系统用户”，OpenAPI 文档层经 web 模块
     * 桥接为 type 含 null（JSpecify @Nullable → OAS 3.1 types 加 null）。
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
