package com.lvpb.scorpio.framework.file.store;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * 文件元数据 Store SPI（31 号 Q1——框架写框架读台账；B-5-3 削面：纯 SPI，实现归能力中心/业务）。
 *
 * @author lvpb
 */
public interface FileMetadataStore {

    /**
     * 新建元数据（上传链⑦——秒传复用也走此：新 fileId 同 objectKey）。
     *
     * @param metadata 元数据（id 生成回填）
     * @return 落库后（含 id）
     */
    FileMetadata insert(FileMetadata metadata);

    /**
     * 按 fileId 查（租户硬边界——跨租户查不到，"不存在"防探测）。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     * @return 元数据（含已删——回收站场景）
     */
    Optional<FileMetadata> findByFileId(Long tenantId, String fileId);

    /**
     * 秒传判定（Q5-Ext——同租户同业务同 checksum+size 的未删记录）。
     *
     * @return 命中的任一记录（复用其 objectKey/bucket/storageConfig）
     */
    Optional<FileMetadata> findInstantMatch(Long tenantId, String businessType,
                                            String businessId, String checksum, long size);

    /**
     * 逻辑删（三段式段 1——记录删除时间）。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     */
    void markDeleted(Long tenantId, String fileId);

    /**
     * 递增下载计数（只计 DOWNLOAD——Q9）。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     */
    void incrementDownloadCount(Long tenantId, String fileId);

    /**
     * 宽限到期候选（清理任务——段 3：deleted=1 且删除时间早于锚点的）。
     *
     * @param before 删除时间早于此
     * @param limit  批上限
     * @return 候选集（逐条查引用后定物理删）
     */
    List<FileMetadata> listGraceExpired(java.time.LocalDateTime before, int limit);

    /**
     * 同租户同 objectKey 的未删引用计数（段 3——=0 才删物理对象）。
     *
     * @return 未删引用数
     */
    long countActiveReferences(Long tenantId, String objectKey);

    /**
     * 物理删元数据行（引用计数=0 时——与对象删除同事务语义由调用方编排）。
     */
    /**
     * 物理删除行（三段式清理第三段——容量回收；区别于 markDeleted 逻辑删）。
     *
     * <p>按租户+fileId 锚定（不暴露物理行主键——B-1b 契约语义化）。</p>
     */
    void deletePhysical(Long tenantId, String fileId);

    /**
     * expireAt 到期候选（临时/导出文件清理——Q8）。
     *
     * @param now 当前时刻
     * @param limit 批上限
     * @return 候选集
     */
    List<FileMetadata> listExpired(java.time.LocalDateTime now, int limit);

    /**
     * 按 owner 维度分页（Q4-Ext——多维查文件列表主路径）。
     *
     * @return 分页结果（offset/limit 简化形态——管理端封装分页对象）
     */
    List<FileMetadata> pageByOwner(Long tenantId, String ownerType, Long ownerId,
                                   int offset, int limit);

    /**
     * 变更回调（配置变更失效类缓存——SDK 客户端缓存同链）。
     */
    default void markChanged() {
    }
}
