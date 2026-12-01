package com.lvpb.scorpio.framework.excel.store;

import java.util.List;

/**
 * Excel 列配置 Store SPI（32 号 Q9——整批替换语义：管理面保存即整组重写。
 * B-5-4 削面：纯 SPI——实现归能力中心/业务自定义）。
 *
 * @author lvpb
 */
public interface ExcelColumnStore {

    /**
     * 整批替换（配置保存形态——先物理清后整批插，简单显式无增量补丁复杂度）。
     *
     * @param tenantId 租户
     * @param configId 所属配置 id
     * @param columns  列配置集（orderNum 即列序）
     */
    void replaceAll(Long tenantId, Long configId, List<ExcelColumnConfig> columns);

    /**
     * 按配置查列（orderNum 升序——运行链直接消费）。
     *
     * @param tenantId 租户
     * @param configId 配置 id
     * @return 列配置集（空集=无列配置）
     */
    List<ExcelColumnConfig> listByConfigId(Long tenantId, Long configId);

    /**
     * 变更回调（缓存失效类——预留）。
     */
    default void markChanged() {
    }
}
