package com.lvpb.scorpio.framework.trans.core;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.trans.core.TransFieldMetaResolver.TransFieldMeta;

import java.util.List;

/**
 * 翻译回填锚（33 号 Q4 第⑤步——单趟扫描的收集产物）。
 *
 * <p><b>设计语义</b>：扫描阶段记引用清单（bean+字段元数据+归一化值列表），
 * 批查后按清单直接定位回填——不做两趟扫描。源值归一化（Q2）在构造期
 * 完成。</p>
 *
 * <p><b>归一化语义边界</b>（评审 P2-7 明示——三种源形态行为差异）：</p>
 * <ul>
 *   <li><b>String + joinSeparator 非空且含分隔符</b>：拆值<b>并 trim</b>、
 *       去空段（{@code "1, 2,3" → [1,2,3]}）；String 单值（无分隔符或不
 *       含分隔符）<b>不 trim</b>（整串原样——分隔符拆分才需要容错空白）；</li>
 *   <li><b>Collection/数组</b>：逐元素 String.valueOf，<b>不拆元素内分隔符</b>
 *       （{@code List["1,2","3"]} 与 {@code "1,2,3"} 行为不同——集合语义
 *       假定元素已是原子值，拆分是 String 场景的容错而非通用约定）；</li>
 *   <li><b>JSON 数组字符串不解析</b>——TypeHandler 标准职责（Q2 用户裁决：
 *       DB JSON 串→TypeHandler→List→trans 从 List 接手）。</li>
 * </ul>
 *
 * @param bean         目标对象（回填宿主）
 * @param meta         字段元数据（source/target 反射+治理位）
 * @param sourceValues 归一化后的源值列表（保序）
 * @author lvpb
 */
public record TransTarget(
        Object bean,
        TransFieldMeta meta,
        List<String> sourceValues) {

    /**
     * 便捷构造（源值归一化内置——Q2 模型）。
     *
     * @param bean       目标对象
     * @param meta       字段元数据
     * @param rawValue   原始值（String/Collection/数组/其他）
     * @return 回填锚（归一化后）
     */
    public static TransTarget of(Object bean, TransFieldMeta meta, Object rawValue) {
        return new TransTarget(bean, meta, normalize(rawValue, meta.joinSeparator()));
    }

    /**
     * 源值归一化（Q2 用户裁决：TypeHandler 管转换 trans 管翻译——
     * JSON 数组字符串不解析）。
     */
    static List<String> normalize(Object rawValue, String joinSeparator) {
        if (ObjectUtil.isNull(rawValue)) {
            return List.of();
        }
        // String：有分隔符拆值；无分隔符单元素（JSON 数组串不解析——TypeHandler 职责）
        if (rawValue instanceof String text) {
            if (!joinSeparator.isEmpty() && text.contains(joinSeparator)) {
                return java.util.Arrays.stream(text.split(java.util.regex.Pattern.quote(joinSeparator)))
                        .map(String::trim).filter(s -> !s.isEmpty()).toList();
            }
            return text.isEmpty() ? List.of() : List.of(text);
        }
        // Collection：直接迭代
        if (rawValue instanceof java.util.Collection<?> collection) {
            return collection.stream()
                    .map(v -> ObjectUtil.isNull(v) ? null : String.valueOf(v))
                    .filter(java.util.Objects::nonNull)
                    .toList();
        }
        // 数组：迭代
        if (rawValue.getClass().isArray()) {
            List<String> values = new java.util.ArrayList<>();
            int length = java.lang.reflect.Array.getLength(rawValue);
            for (int i = 0; i < length; i++) {
                Object element = java.lang.reflect.Array.get(rawValue, i);
                if (ObjectUtil.isNotNull(element)) {
                    values.add(String.valueOf(element));
                }
            }
            return values;
        }
        // 其他：单元素
        return List.of(String.valueOf(rawValue));
    }
}
