package com.lvpb.scorpio.framework.trans.spi;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 只读字典标签。无增删改。
 *
 * <p>运行期只返回启用项。停用项不要放进返回值，框架按未知值策略处理。
 * 多个 Bean 按 {@code @Order} 升序拼接：同一值先返回非空标签的胜出，
 * 同一次批查把尚未命中的值分给下一个实现。</p>
 *
 * <p>{@link #labelsOf} 是批量正主。只实现 {@link #labelOf}、没有覆盖
 * {@code labelsOf} 时，装配期告警一次，批查退化为逐条 {@code labelOf}。</p>
 *
 * <p>实现方不感知缓存。{@code tenantId} 为 null 表示无租户，不得改写成 1。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface DictLabelProvider {

    /**
     * 单值标签。
     *
     * @param dictType 字典类型
     * @param value    字典值
     * @param tenantId 租户；null 表示无租户
     * @return 标签；null 表示未知
     */
    @Nullable
    String labelOf(String dictType, String value, @Nullable Long tenantId);

    /**
     * 批量标签。有批量查询能力时必须覆盖；默认实现逐条调用 {@link #labelOf}。
     *
     * @param dictType 字典类型
     * @param values   已去重的值
     * @param tenantId 租户；null 表示无租户
     * @return 值到标签；未命中的值不放入
     */
    default Map<String, String> labelsOf(String dictType, Collection<String> values, @Nullable Long tenantId) {
        Map<String, String> result = new LinkedHashMap<>();
        if (Objects.isNull(values) || values.isEmpty()) {
            return result;
        }
        for (String value : values) {
            if (Objects.isNull(value)) {
                continue;
            }
            String label = labelOf(dictType, value, tenantId);
            if (Objects.nonNull(label)) {
                result.put(value, label);
            }
        }
        return result;
    }

    /**
     * 全量标签到值，供下拉和导入校验。只含启用项。展示翻译不把标签翻回值。
     *
     * @param dictType 字典类型
     * @param tenantId 租户；null 表示无租户
     * @return 标签到值；缺省空表
     */
    default Map<String, String> allLabels(String dictType, @Nullable Long tenantId) {
        return new LinkedHashMap<>();
    }

    /**
     * 下拉标签列表。
     *
     * @param dictType 字典类型
     * @param tenantId 租户；null 表示无租户
     * @return 标签，顺序与 {@link #allLabels} 一致
     */
    default List<String> labelList(String dictType, @Nullable Long tenantId) {
        return List.copyOf(allLabels(dictType, tenantId).keySet());
    }
}
