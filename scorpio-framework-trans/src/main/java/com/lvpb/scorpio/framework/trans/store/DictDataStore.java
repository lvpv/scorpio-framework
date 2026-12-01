package com.lvpb.scorpio.framework.trans.store;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 
 * 字典数据 Store SPI（33 号 Q9——批查面为第一公民）。
 *
 * <p><b>B-5-5 削面</b>：纯 SPI——实现归能力中心（CenterDictDataStore）
 * 或业务注册；dict-store-enabled 开启且缺席时防线 TRANS_DICT_STORE_REQUIRED
 * 显式失败。</p>
 *
 * @author lvpb
 */
public interface DictDataStore {

    /**
     * 新建。
     *
     * @param dictData 字典数据（id 回填）
     * @return 落库后
     */
    DictData insert(DictData dictData);

    /**
     * 更新（管理面——按 id）。
     *
     * @param dictData 字典数据（id 必填）
     */
    void update(DictData dictData);

    /**
     * 按值查标签（单值——labelOf 的回源）。
     *
     * @param tenantId 租户
     * @param dictType 类型编码
     * @param value    字典值
     * @return 字典数据
     */
    Optional<DictData> findByValue(Long tenantId, String dictType, String value);

    /**
     * 按值集批查（IN——labelsOf 的回源，N+1 消除正主）。
     *
     * @param tenantId 租户
     * @param dictType 类型编码
     * @param values   值集（已去重的 miss 值）
     * @return 值→字典数据映射
     */
    Map<String, DictData> listByValues(Long tenantId, String dictType, Collection<String> values);

    /**
     * 类型下全量（allLabels 的回源——enabled 按 sort 升序）。
     *
     * @param tenantId 租户
     * @param dictType 类型编码
     * @return 数据集（有序）
     */
    List<DictData> listByType(Long tenantId, String dictType);

    /**
     * 逻辑删。
     *
     * @param tenantId 租户
     * @param id       主键
     */
    void markDeleted(Long tenantId, Long id);
}
