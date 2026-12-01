package com.lvpb.scorpio.framework.trans.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 字典类型（33 号 Q9——分组的注册锚）。
 *
 * @param id         自增主键
 * @param tenantId   租户
 * @param dictType   类型编码（租户内唯一——@TranslateField.dictType 引用此值）
 * @param dictName   类型名（管理面展示）
 * @param dictGroup  分组（缺省空=未分组——管理界面按领域归类检索；
 *                   分组是管理标签非业务实体，独立表成本不对等——
 *                   将来升级独立表字符串列改外键平滑迁移）
 * @param remark     备注
 * @param enabled    启用
 * @param createTime 创建时间
 * @param updateTime 更新时间
 * @author lvpb
 */
public record DictType(
        Long id,
        Long tenantId,
        String dictType,
        String dictName,
        String dictGroup,
        @Nullable String remark,
        boolean enabled,
        LocalDateTime createTime,
        LocalDateTime updateTime) {
}
