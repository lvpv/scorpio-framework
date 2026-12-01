package com.lvpb.scorpio.framework.trans.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 字典数据（33 号 Q9——值-标签-样式对，颜色双列用户裁决补强）。
 *
 * <p><b>颜色双列</b>：同一 dict_value 用什么颜色渲染是数据配置不是代码
 * （不同租户/不同字典项颜色随数据走——前端组件不可能预先知道）。
 * {@code styleType} 预设类型（default/primary/success/warning/danger——
 * 对齐 Element/AntD tag type 前端直接映射）；{@code color} 自定义色值
 * （#FF5733——styleType 不够用时精确指定；空则用 styleType，两者都空=无样式）。
 * 消费方是前端 tag 渲染——不影响翻译链（labelOf 只返回 label）也不进
 * excel 下拉（单元格样式不是字典数据的事）。</p>
 *
 * @param id         自增主键
 * @param tenantId   租户
 * @param dictType   所属类型编码
 * @param dictValue  字典值（同租户同类型内唯一）
 * @param dictLabel  字典标签（翻译产物）
 * @param styleType  预设样式类型（空=无）
 * @param color      自定义色值（空=用 styleType）
 * @param sort       排序（升序——allLabels 保序锚）
 * @param isDefault  表单缺省值（新增表单某字段默认选此项）
 * @param enabled    启用
 * @param createTime 创建时间
 * @param updateTime 更新时间
 * @author lvpb
 */
public record DictData(
        Long id,
        Long tenantId,
        String dictType,
        String dictValue,
        String dictLabel,
        @Nullable String styleType,
        @Nullable String color,
        int sort,
        boolean isDefault,
        boolean enabled,
        LocalDateTime createTime,
        LocalDateTime updateTime) {
}
