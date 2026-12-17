package com.lvpb.scorpio.framework.trans.dict;

import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.trans.core.TranslationService;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * excel 字典桥。下拉和导入校验走全量标签；导出 {@code toLabel} 走字典缓存，
 * 同一次导出同一字典类型复用映射。展示层不做标签到值的反向翻译。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class TransDictProviderAdapter implements ExcelDictProvider {

    private final TranslationService translationService;

    /**
     * @param translationService 翻译门面（与注解共用字典缓存）
     */
    public TransDictProviderAdapter(TranslationService translationService) {
        this.translationService = translationService;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param dictType 字典类型
     * @return 键值结果
     */
    @Override
    public Map<String, String> labelValueMap(String dictType) {
        return translationService.dictEntries(dictType);
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param dictType 字典类型
     * @return 结果集合
     */
    @Override
    public List<String> dropdownLabels(String dictType) {
        return List.copyOf(translationService.dictEntries(dictType).keySet());
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param dictType 字典类型
     * @param value 值
     * @return 文本
     */
    @Override
    public @Nullable String toLabel(String dictType, @Nullable String value) {
        return translationService.exportLabel(dictType, value);
    }
}
