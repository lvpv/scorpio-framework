package com.lvpb.scorpio.framework.excel.store;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Excel 配置 Store SPI（32 号 Q9——判据链第七次：框架读业务面窄口。B-5-4 削面：
 * 纯 SPI——官方 store.mybatis 实现已整删，实现归能力中心（L2）/业务自定义（L3），
 * 缺席时治理链防线 EXCEL_CONFIG_STORE_REQUIRED 显式失败）。
 *
 * <p><b>装配条件</b>（Q1 三开关联动）：mask/permission 任一开启才装配
 * （A 场景零表零负担——SPI Bean 缺席时注册式链路显式报配置不存在而非 NPE）。</p>
 *
 * @author lvpb
 */
public interface ExcelConfigStore {

    /**
     * 新建。
     *
     * @param config 配置（id 回填）
     * @return 落库后（含 id）
     */
    ExcelConfig insert(ExcelConfig config);

    /**
     * 更新（管理面——按 id）。
     *
     * @param config 配置（id 必填）
     */
    void update(ExcelConfig config);

    /**
     * 按注册键查（租户硬边界+enabled=1 未删——跨租户查不到）。
     *
     * @param tenantId  租户
     * @param configKey 注册键
     * @return 配置
     */
    Optional<ExcelConfig> findByKey(Long tenantId, String configKey);

    /**
     * 按主键查（租户硬边界）。
     *
     * @param tenantId 租户
     * @param id       主键
     * @return 配置
     */
    Optional<ExcelConfig> findById(Long tenantId, Long id);

    /**
     * 租户内全量（管理面列表）。
     *
     * @param tenantId 租户
     * @return 配置集（含停用——管理面可见性宽于运行面）
     */
    List<ExcelConfig> listByTenant(Long tenantId);

    /**
     * 逻辑删。
     *
     * @param tenantId 租户
     * @param id       主键
     */
    void markDeleted(Long tenantId, Long id);

    /**
     * 变更回调（缓存失效类——预留）。
     *
     * @param configKey 变更的注册键（null=全量）
     */
    default void markChanged(@Nullable String configKey) {
    }
}
