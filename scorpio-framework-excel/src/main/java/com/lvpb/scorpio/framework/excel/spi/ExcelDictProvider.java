package com.lvpb.scorpio.framework.excel.spi;

import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * 字典提供者 SPI（32 号 Q8/G4——模板下拉/导入字典校验/导出翻译三消费点）。
 *
 * <p>业务注册对接 trans 模块字典（接口先行模块后至）。无注册时字典下拉/
 * 字典校验降级跳过（不炸模板生成）。</p>
 *
 * @author lvpb
 */
public interface ExcelDictProvider {

    /**
     * 字典标签→值映射（导入校验：用户填标签转值；导出：值转标签）。
     *
     * @param dictType 字典类型
     * @return 标签到值的映射（key=标签 value=值）；无此字典空表
     */
    Map<String, String> labelValueMap(String dictType);

    /**
     * 下拉选项标签列表（模板生成——按字典顺序）。
     *
     * @param dictType 字典类型
     * @return 标签列表；无此字典空表
     */
    default List<String> dropdownLabels(String dictType) {
        return List.copyOf(labelValueMap(dictType).keySet());
    }

    /**
     * 值翻译为标签（导出翻译——DICT 列）。
     *
     * @param dictType 字典类型
     * @param value    字典值
     * @return 标签；未命中原值返回
     */
    default @Nullable String toLabel(String dictType, @Nullable String value) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        return labelValueMap(dictType).entrySet().stream()
                .filter(e -> e.getValue().equals(value))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(value);
    }
}
