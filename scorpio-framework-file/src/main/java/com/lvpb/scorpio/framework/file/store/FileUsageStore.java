package com.lvpb.scorpio.framework.file.store;

import com.lvpb.scorpio.framework.file.constant.FileConstants;

import java.util.List;
import java.util.Optional;

/**
 * 空间占用 Store SPI（31 号 Q4-Ext——O(1) 增量维护换 O(1) 查询；B-5-3 削面：纯 SPI，实现归能力中心/业务）。
 *
 * @author lvpb
 */
public interface FileUsageStore {

    /**
     * 增量计入（上传链⑦——owner 行+租户总量行两笔；upsert 语义。租户总量行
     * 固定 {@code ownerType=FileMetadata.OWNER_TENANT, ownerId=}
     * {@link FileConstants#TENANT_OWNER_ID}——跨实现对齐锚，业务实现两笔都必须落）。
     *
     * @param tenantId  租户
     * @param ownerType 归属类型
     * @param ownerId   归属 ID
     * @param bytes     增量字节
     */
    void increment(Long tenantId, String ownerType, Long ownerId, long bytes);

    /**
     * 增量扣减（物理删除时——引用计数=0 的对象清理）。
     */
    void decrement(Long tenantId, String ownerType, Long ownerId, long bytes);

    /**
     * 查占用（配额校验+统计查询）。
     *
     * @return 占用行；无记录为空（视为 0）
     */
    Optional<FileUsage> find(Long tenantId, String ownerType, Long ownerId);

    /**
     * 租户下某类型的全部归属行（排行/图表——管理端）。
     *
     * @return 占用行集（按 usedBytes 降序）
     */
    List<FileUsage> listByTenantAndType(Long tenantId, String ownerType);

    /**
     * 租户配额上限（Q8 层级第一档——租户级 Store 配置行；空=回落全局缺省）。
     */
    Optional<String> tenantQuota(Long tenantId);
}
