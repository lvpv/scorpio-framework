package com.lvpb.scorpio.framework.file.store;

import java.util.List;
import java.util.Optional;

/**
 * 存储配置 Store SPI（31 号 Q3——管理端 CRUD 数据面，框架读；B-5-3 削面：纯 SPI，实现归能力中心/业务）。
 *
 * <p><b>写入端防线</b>（管理端 Service 责任——Store 实现兜底）：禁用/删除默认
 * 配置前必须先切换默认；secret 以 FPC1 密文存储。</p>
 *
 * @author lvpb
 */
public interface StorageConfigStore {

    /**
     * 主键查。
     *
     * @param id 配置 ID
     * @return 配置
     */
    Optional<StorageConfig> findById(Long id);

    /**
     * 默认启用的配置（上传链配置选择序第二档）。
     *
     * @return 默认配置；无默认配置为空
     */
    Optional<StorageConfig> findDefault();

    /**
     * 全量启用配置（管理端列表/校验用）。
     *
     * @return 配置集
     */
    List<StorageConfig> listEnabled();

    /**
     * 变更回调（SDK 客户端缓存失效——Q3 markChanged 链）。
     */
    default void markChanged() {
    }
}
