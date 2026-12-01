package com.lvpb.scorpio.framework.file.service;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.constant.FileConstants;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.spi.FileAccessContext;
import com.lvpb.scorpio.framework.file.spi.FileOwnerResolver;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileMetadataStore;
import com.lvpb.scorpio.framework.file.store.FileUsage;
import com.lvpb.scorpio.framework.file.store.FileUsageStore;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * 多维空间占用查询门面（31 号 Q4-Ext——统计支持面，业务层搭自己的统计页面）。
 *
 * <p><b>分层定位</b>：统计功能归业务层，framework 提供查询支持——usageOfXxx
 * 聚合查询 + listFilesXxx 维度检索 + 多租户用户查询归调用方组合（cache 四档
 * 身份已有归属关系，框架不建全局用户表）。</p>
 *
 * @author lvpb
 */
public class FileUsageQueryService {

    private final FileUsageStore usageStore;
    private final FileMetadataStore metadataStore;

    /**
     * 构造注入。
     *
     * @param usageStore     占用 Store
     * @param metadataStore  元数据 Store
     */
    public FileUsageQueryService(@Nullable FileUsageStore usageStore, @Nullable FileMetadataStore metadataStore) {
        this.usageStore = usageStore;
        this.metadataStore = metadataStore;
    }

    /**
     * 租户总占用。
     *
     * @param tenantId 租户
     * @return 占用（无记录=0）
     */
    public FileUsage usageOfTenant(Long tenantId) {
        return usageStore.find(tenantId, FileMetadata.OWNER_TENANT, FileConstants.TENANT_OWNER_ID)
                .orElse(new FileUsage(tenantId, FileMetadata.OWNER_TENANT,
                        FileConstants.TENANT_OWNER_ID, 0L, 0L, null));
    }

    /**
     * 指定归属占用（部门/个人/IM 群——ownerType 开放枚举）。
     *
     * @param tenantId  租户
     * @param ownerType USER/DEPT/ORG/IM_GROUP/...
     * @param ownerId   归属 ID
     * @return 占用（无记录=0）
     */
    public FileUsage usageOf(Long tenantId, String ownerType, Long ownerId) {
        return usageStore.find(tenantId, ownerType, ownerId)
                .orElse(new FileUsage(tenantId, ownerType, ownerId, 0L, 0L, null));
    }

    /**
     * 租户下某类型全部归属排行（管理端图表）。
     *
     * @param tenantId  租户
     * @param ownerType 归属类型
     * @return 占用行集（usedBytes 降序）
     */
    public List<FileUsage> usageRanking(Long tenantId, String ownerType) {
        return usageStore.listByTenantAndType(tenantId, ownerType);
    }

    /**
     * 按归属维度查文件列表（分页简化形态——offset/limit，管理端封装分页对象）。
     *
     * @param tenantId  租户
     * @param ownerType 归属类型
     * @param ownerId   归属 ID
     * @param page      页码（1 起）
     * @param pageSize  页大小
     * @return 文件元数据集
     */
    public List<FileMetadata> listFilesOf(Long tenantId, String ownerType, Long ownerId,
                                          int page, int pageSize) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(pageSize, 1), 200);
        return metadataStore.pageByOwner(tenantId, ownerType, ownerId,
                (safePage - 1) * safeSize, safeSize);
    }
}
