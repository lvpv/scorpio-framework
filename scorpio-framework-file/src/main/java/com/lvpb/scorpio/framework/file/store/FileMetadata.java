package com.lvpb.scorpio.framework.file.store;

import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.spi.FileRole;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;

/**
 * 文件元数据（一个 fileId 对应一行；字节在 {@link FileBlob}）。
 *
 * <p>{@code businessType}/{@code businessId} 只是可选挂接元数据，<b>不参与鉴权</b>。
 * 鉴权看 {@code role} + {@code audience} + Grant。缺省受众为 {@link FileAudience#PRIVATE}。</p>
 *
 * @param id                 主键
 * @param tenantId           租户（跨租户不复用块）
 * @param fileId             对外文件 ID
 * @param storageConfigId    存储配置
 * @param storageType        local / s3
 * @param bucket             桶
 * @param objectKey          对象键
 * @param originalName       原始文件名
 * @param extension          扩展名
 * @param contentType        MIME
 * @param size               字节
 * @param checksum           sha256
 * @param audience           受众
 * @param role               附着或库文件
 * @param blobId             内容块
 * @param audienceVersion    受众版本（变更后旧票失效）
 * @param ownerType          占用归责类型
 * @param ownerId            占用归责 ID
 * @param businessType       可选挂接，不参与鉴权
 * @param businessId         可选挂接，不参与鉴权
 * @param uploaderId         上传者
 * @param groupId            分组
 * @param expireAt           过期时间
 * @param downloadCount      下载次数（只计 DOWNLOAD）
 * @param thumbnailObjectKey 缩略图键
 * @param deleted            逻辑删
 * @param deletedTime        删除时间
 * @param createTime         创建时间
 * @param updateTime         更新时间
 * @author lvpb
 * @since 2026-12-02
 */
public record FileMetadata(
        Long id,
        Long tenantId,
        String fileId,
        Long storageConfigId,
        String storageType,
        String bucket,
        String objectKey,
        String originalName,
        String extension,
        String contentType,
        long size,
        String checksum,
        FileAudience audience,
        FileRole role,
        @Nullable Long blobId,
        int audienceVersion,
        String ownerType,
        Long ownerId,
        @Nullable String businessType,
        @Nullable String businessId,
        @Nullable Long uploaderId,
        @Nullable Long groupId,
        @Nullable LocalDateTime expireAt,
        long downloadCount,
        @Nullable String thumbnailObjectKey,
        boolean deleted,
        @Nullable LocalDateTime deletedTime,
        LocalDateTime createTime,
        LocalDateTime updateTime) {

    /**
     * owner_type 常量（开放枚举的已知值——业务可自定）。
     */
    public static final String OWNER_TENANT = "TENANT";
    public static final String OWNER_USER = "USER";
    public static final String OWNER_DEPT = "DEPT";
    public static final String OWNER_ORG = "ORG";
    public static final String OWNER_IM_GROUP = "IM_GROUP";
}
