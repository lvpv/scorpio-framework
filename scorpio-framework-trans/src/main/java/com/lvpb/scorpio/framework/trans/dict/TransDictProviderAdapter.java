package com.lvpb.scorpio.framework.trans.dict;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.trans.spi.DictLabelProvider;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * excel G4 桥接适配器（33 号 Q9-Ext——闭环最后一环）。
 *
 * <p><b>三映射</b>：{@code labelValueMap}（label→value——excel 导入校验
 * 方向：模板里的标签翻译回值）/{@code dropdownLabels}（模板下拉选项——
 * label 列表保序）/ {@code toLabel}（导出翻译——值→标签）。</p>
 *
 * <p><b>业务零胶水</b>：引 trans + 开 dict-store-enabled → excel 模板
 * 下拉/导入校验/导出翻译三消费点即刻激活——G4 预留的"接口先行模块后至"
 * 承诺兑现（32 号评审 G4 原文）。{@code @ConditionalOnClass} 两模块同在场
 * 自动装配；只引 trans 不引 excel 时本类不加载（trans→excel 仅 optional
 * 编译可见——mybatis 模块先例第三次）。</p>
 *
 * <p><b>Provider 注入</b>（双层评审 G2 顺序敏感点处置）：注入
 * {@code ObjectProvider<DictLabelProvider>} 而非具体实现——官方
 * （StoreDictLabelProvider——B-5-5 削面后官方编排件）/业务自定义/缺席
 * 三态自适应，装配顺序无感。</p>
 *
 * @author lvpb
 */
public class TransDictProviderAdapter implements ExcelDictProvider {

    private final DictLabelProvider delegate;

    /**
     * 构造注入（delegate 由装配层从 ObjectProvider 解析——官方或业务实现）。
     *
     * @param delegate 字典 Provider（实际在位者）
     */
    public TransDictProviderAdapter(DictLabelProvider delegate) {
        this.delegate = delegate;
    }

    @Override
    public Map<String, String> labelValueMap(String dictType) {
        // label→value（excel 导入校验方向——FesodStreamReader 校验层"值不在字典范围内"的依据）
        return delegate.allLabels(dictType);
    }

    @Override
    public List<String> dropdownLabels(String dictType) {
        // 模板下拉选项（保序——sort 锚）
        return delegate.labelList(dictType);
    }

    @Override
    public @Nullable String toLabel(String dictType, @Nullable String value) {
        // 导出翻译（值→标签）
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        return delegate.labelOf(dictType, value);
    }
}
