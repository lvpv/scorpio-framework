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
 */
public class TransDictProviderAdapter implements ExcelDictProvider {

    private final TranslationService translationService;

    /**
     * @param translationService 翻译门面（与注解共用字典缓存）
     */
    public TransDictProviderAdapter(TranslationService translationService) {
        this.translationService = translationService;
    }

    @Override
    public Map<String, String> labelValueMap(String dictType) {
        return translationService.dictEntries(dictType);
    }

    @Override
    public List<String> dropdownLabels(String dictType) {
        return List.copyOf(translationService.dictEntries(dictType).keySet());
    }

    @Override
    public @Nullable String toLabel(String dictType, @Nullable String value) {
        return translationService.exportLabel(dictType, value);
    }
}
