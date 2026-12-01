package com.lvpb.scorpio.framework.trans.store;

import java.util.List;
import java.util.Optional;

/** 
 * 字典类型 Store SPI（33 号 Q9——Store SPI 判据链第八次：框架读业务面窄口）。
 *
 * <p><b>B-5-5 削面</b>：纯 SPI——实现归能力中心（CenterDictTypeStore）
 * 或业务注册；治理校验缺席时宽容跳过（类型 Store 非防线必需件）。</p>
 *
 * <p><b>装配条件</b>：dict-store-enabled 开启（缺省 false——A 场景零表）。</p>
 *
 * @author lvpb
 */
public interface DictTypeStore {

    /**
     * 新建。
     *
     * @param dictType 字典类型（id 回填）
     * @return 落库后
     */
    DictType insert(DictType dictType);

    /**
     * 更新（管理面——按 id）。
     *
     * @param dictType 字典类型（id 必填）
     */
    void update(DictType dictType);

    /**
     * 按类型编码查（租户硬边界+enabled——跨租户查不到）。
     *
     * @param tenantId 租户
     * @param dictType 类型编码
     * @return 字典类型
     */
    Optional<DictType> findByType(Long tenantId, String dictType);

    /**
     * 租户内全量（管理面列表）。
     *
     * @param tenantId 租户
     * @return 类型集（含停用——管理面可见性宽于运行面）
     */
    List<DictType> listByTenant(Long tenantId);

    /**
     * 逻辑删。
     *
     * @param tenantId 租户
     * @param id       主键
     */
    void markDeleted(Long tenantId, Long id);
}
