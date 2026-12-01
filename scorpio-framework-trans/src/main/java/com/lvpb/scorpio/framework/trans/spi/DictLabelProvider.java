package com.lvpb.scorpio.framework.trans.spi;

import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 字典翻译数据源 SPI（33 号 Q3——字典场景：值→标签，按 dictType 分组）。
 *
 * <p><b>三方法层级</b>：{@link #labelOf} 必实现（业务最小面仅此一个方法
 * ——简单 Provider 三行代码接入）/ {@link #labelsOf} 可覆盖（缺省循环
 * 兜底，有 IN 查询能力时覆盖）/ {@link #allLabels} 可覆盖（excel 模板
 * 下拉/导入校验的衔接锚——Q9-Ext 闭环关键接口）。</p>
 *
 * <p><b>缓存契约</b>：实现方永不感知缓存——框架统一在批查前探测
 * （Q4 第⑦步），{@code labelsOf}/{@code allLabels} 只见 miss 值。</p>
 *
 * <p><b>多实例语义</b>（Q1-Ext）：字典数据建议低频变更+共享缓存
 * （cache 模块 Redis 形态全服务共视）——变更时发布
 * {@code DictChangedEvent} 触发整清（字典 Store 写操作内聚发布——能力中心
 * 实现契约；业务 Store 实现可手动发）。</p>
 *
 * @author lvpb
 */
public interface DictLabelProvider {

    /**
     * 单值查询标签（缓存优先——框架批查前已探测，miss 值才到这）。
     *
     * @param dictType 字典类型
     * @param value    字典值
     * @return 标签（null=未知值——按 unknown-value-policy 处理）
     */
    @Nullable
    String labelOf(String dictType, String value);

    /**
     * 批量查询标签（N+1 消除正主——缺省循环调 labelOf，
     * 有 IN 查询能力时覆盖本方法）。
     *
     * @param dictType 字典类型
     * @param values   值集（已去重的 miss 值）
     * @return 值→标签映射（查不到的值不进 Map——按未知值策略处理）
     */
    default Map<String, String> labelsOf(String dictType, Collection<String> values) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String value : values) {
            String label = labelOf(dictType, value);
            if (ObjectUtil.isNotNull(label)) {
                result.put(value, label);
            }
        }
        return result;
    }

    /**
     * 全量标签（excel 衔接锚——模板下拉选项/导入校验的 label→value 映射；
     * 缺省空实现=不支持全量，excel 下拉降级为空列表）。
     *
     * @param dictType 字典类型
     * @return 标签→值映射（保序——LinkedHashMap 语义由实现方保证）
     */
    default Map<String, String> allLabels(String dictType) {
        return new LinkedHashMap<>();
    }

    /**
     * 全量标签的 label 列表（下拉选项便捷形态——缺省取 allLabels 键集）。
     *
     * @param dictType 字典类型
     * @return 标签列表（有序）
     */
    default List<String> labelList(String dictType) {
        return List.copyOf(allLabels(dictType).keySet());
    }
}
