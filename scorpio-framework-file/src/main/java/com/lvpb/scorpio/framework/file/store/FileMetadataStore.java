package com.lvpb.scorpio.framework.file.store;

import com.lvpb.scorpio.framework.file.spi.FileAudience;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 文件元数据 Store SPI（框架写框架读；实现在进程内台账或平台 JDBC）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface FileMetadataStore {

    /**
     * 新建元数据（新 fileId；秒传复用同一 blob）。
     *
     * @param metadata 元数据（id 由实现回填）
     * @return 落库后
     */
    FileMetadata insert(FileMetadata metadata);

    /**
     * 按 fileId 查（租户硬边界——跨租户表现为不存在）。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     * @return 元数据（含已删）
     */
    Optional<FileMetadata> findByFileId(Long tenantId, String fileId);

    /**
     * 全局按 fileId 查（公开 URL 用；fileId 为不可猜测 UUID）。
     *
     * @param fileId 文件 ID
     * @return 元数据
     */
    Optional<FileMetadata> findByFileIdGlobal(String fileId);

    /**
     * 同租户同摘要同大小的未删记录（秒传键不含 business）。
     *
     * @param tenantId 租户
     * @param checksum sha256
     * @param size     字节
     * @return 命中的任一记录
     */
    Optional<FileMetadata> findInstantMatch(Long tenantId, String checksum, long size);

    /**
     * 更新受众并写入新版本（旧票失效）。
     *
     * @param tenantId        租户
     * @param fileId          文件 ID
     * @param audience        新受众
     * @param audienceVersion 新版本
     */
    void updateAudience(Long tenantId, String fileId, FileAudience audience, int audienceVersion);

    /**
     * 逻辑删。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     */
    void markDeleted(Long tenantId, String fileId);

    /**
     * 递增下载计数（只计 DOWNLOAD）。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     */
    void incrementDownloadCount(Long tenantId, String fileId);

    /**
     * 宽限到期候选。
     *
     * @param before 删除时间早于此
     * @param limit  批上限
     * @return 候选
     */
    List<FileMetadata> listGraceExpired(LocalDateTime before, int limit);

    /**
     * 同租户同 objectKey 的未删引用数（0 才删物理对象）。
     *
     * @param tenantId  租户
     * @param objectKey 对象键
     * @return 未删引用数
     */
    long countActiveReferences(Long tenantId, String objectKey);

    /**
     * 物理删除行。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     */
    void deletePhysical(Long tenantId, String fileId);

    /**
     * expireAt 到期候选。
     *
     * @param now   当前时刻
     * @param limit 批上限
     * @return 候选
     */
    List<FileMetadata> listExpired(LocalDateTime now, int limit);

    /**
     * 按 owner 分页。
     *
     * @param tenantId  租户
     * @param ownerType 归属类型
     * @param ownerId   归属 ID
     * @param offset    偏移
     * @param limit     条数
     * @return 行
     */
    List<FileMetadata> pageByOwner(Long tenantId, String ownerType, Long ownerId, int offset, int limit);

    /**
     * 变更回调。
     */
    default void markChanged() {
    }
}
