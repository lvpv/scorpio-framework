package com.lvpb.scorpio.framework.trans.dict;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.trans.spi.DictLabelProvider;
import com.lvpb.scorpio.framework.trans.store.DictData;
import com.lvpb.scorpio.framework.trans.store.DictDataStore;
import com.lvpb.scorpio.framework.trans.store.DictTypeStore;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 官方字典 Provider（33 号 Q9——实现 DictLabelProvider 三方法，天然批查能力；
 * 业务自定义 Bean 恒优先 @ConditionalOnMissingBean）。
 *
 * <p><b>B-5-5 削面修正</b>：原 MybatisDictLabelProvider 更名——本类自始就是
 * 基于 DictDataStore/DictTypeStore 两 SPI 的纯编排件（零 mybatis 依赖），原名
 * 绑定已删除的 store.mybatis 实现属名称误导。Store 实现归能力中心
 * （CenterDictDataStore/CenterDictTypeStore）或业务注册。
 *
 * <p><b>租户契约</b>（SPI 条款——实现自行隔离）：从 TenantContext 取当前
 * 租户；<b>无租户上下文提前返回空</b>（评审 P2-5——显式判 null 而非依赖
 * SQL tenant_id=NULL 永假的隐式行为：语义自文档+省一次 DB 往返+防未来
 * Store 实现[如内存桩]遗漏 null 语义）。</p>
 *
 * @author lvpb
 */
public class StoreDictLabelProvider implements DictLabelProvider {

    private final DictDataStore dataStore;

    /**
     * 类型 Store（可空——41 号遗留⑥ dictType 语义接入点：类型级 enabled 治理；
     * dict-store-enabled=false 时缺席，校验跳过，业务自带 Provider 场景框架不越权）。
     */
    private final @Nullable DictTypeStore typeStore;

    /**
     * 构造注入（治理校验缺席形态）。
     *
     * @param dataStore 字典数据 Store
     */
    public StoreDictLabelProvider(DictDataStore dataStore) {
        this(dataStore, null);
    }

    /**
     * 构造注入（类型治理在场形态）。
     *
     * @param dataStore 字典数据 Store
     * @param typeStore 类型 Store（可空——缺席时全量面不校验类型停用）
     */
    public StoreDictLabelProvider(DictDataStore dataStore, @Nullable DictTypeStore typeStore) {
        this.dataStore = dataStore;
        this.typeStore = typeStore;
    }

    @Override
    public @Nullable String labelOf(String dictType, String value) {
        Long tenantId = TenantContext.getTenantId();
        if (ObjectUtil.isNull(tenantId)) {
            return null; // 无租户上下文：无字典可查（提前返回——语义自文档）
        }
        return dataStore.findByValue(tenantId, dictType, value)
                .map(DictData::dictLabel).orElse(null);
    }

    @Override
    public Map<String, String> labelsOf(String dictType, Collection<String> values) {
        Long tenantId = TenantContext.getTenantId();
        if (ObjectUtil.isNull(tenantId) || values.isEmpty()) {
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        dataStore.listByValues(tenantId, dictType, values)
                .forEach((value, data) -> result.put(value, data.dictLabel()));
        return result;
    }

    @Override
    public Map<String, String> allLabels(String dictType) {
        Long tenantId = TenantContext.getTenantId();
        if (ObjectUtil.isNull(tenantId) || !isTypeEnabled(tenantId, dictType)) {
            return new LinkedHashMap<>();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (DictData data : dataStore.listByType(tenantId, dictType)) {
            result.put(data.dictLabel(), data.dictValue());
        }
        return result;
    }

    @Override
    public List<String> labelList(String dictType) {
        Long tenantId = TenantContext.getTenantId();
        if (ObjectUtil.isNull(tenantId)) {
            return List.of();
        }
        return dataStore.listByType(tenantId, dictType).stream()
                .map(DictData::dictLabel).toList();
    }

    /**
     * 类型治理校验（41 号遗留⑥——dictType 语义：类型停用 → 全量面按空处理）。
     *
     * <p>仅全量面（allLabels/labelList——excel 下拉/导入校验）与类型回源使用；
     * 单值翻译（labelOf/labelsOf）不校验——历史数据导出场景宽容。Store 缺席
     * （dict-store-enabled=false）恒 true（治理缺席不拦截翻译）。</p>
     *
     * @param tenantId 租户
     * @param dictType 字典类型
     * @return true=启用或治理缺席
     */
    private boolean isTypeEnabled(Long tenantId, String dictType) {
        DictTypeStore store = typeStore;
        if (ObjectUtil.isNull(store)) {
            return true;
        }
        return store.findByType(tenantId, dictType)
                .map(type -> type.enabled())
                .orElse(true); // 类型未登记（只建了数据未建类型）——宽容不拦截
    }
}
