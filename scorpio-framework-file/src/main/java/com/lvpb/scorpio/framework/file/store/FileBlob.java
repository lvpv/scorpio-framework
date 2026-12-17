package com.lvpb.scorpio.framework.file.store;

import java.time.LocalDateTime;

/**
 * 内容块（契约 23——唯一键 {@code (tenantId, sha256, size)}；跨租户永不共享）。
 *
 * @param id              主键
 * @param tenantId        租户
 * @param sha256          内容摘要
 * @param size            字节
 * @param storageConfigId 存储配置
 * @param storageType     local / s3
 * @param bucket          桶
 * @param objectKey       对象键
 * @param refCount        未删除文件引用数
 * @param createTime      创建时间
 * @author lvpb
 * @since 2026-12-13
 */
public record FileBlob(
        Long id,
        Long tenantId,
        String sha256,
        long size,
        Long storageConfigId,
        String storageType,
        String bucket,
        String objectKey,
        int refCount,
        LocalDateTime createTime) {
}
