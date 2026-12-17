package com.lvpb.scorpio.framework.file.service;

import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.spi.FileRole;
import lombok.Builder;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;

/**
 * 上传命令。
 *
 * <p>受众缺省 {@link FileAudience#PRIVATE}，角色缺省 {@link FileRole#LIBRARY}。
 * {@code businessType}/{@code businessId} 只作挂接，不参与鉴权与秒传键。
 * {@code instantUploadEnabled=false} 时跳过内容块去重（如必须独立物理对象的场景）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Builder
public record FileUploadCommand(
        InputStream stream,
        String originalName,
        String contentType,
        @Nullable Long size,
        @Nullable FileAudience audience,
        @Nullable FileRole role,
        @Nullable String ownerType,
        @Nullable Long ownerId,
        @Nullable String businessType,
        @Nullable String businessId,
        @Nullable Long groupId,
        @Nullable Long storageConfigId,
        @Nullable String expireAtIso,
        boolean instantUploadEnabled) {

    /**
     * @param stream       内容流
     * @param originalName 原始名
     * @param contentType  MIME
     * @return 命令（默认允许内容块去重）
     */
    public static FileUploadCommand of(InputStream stream, String originalName, String contentType) {
        return FileUploadCommand.builder()
                .stream(stream)
                .originalName(originalName)
                .contentType(contentType)
                .instantUploadEnabled(true)
                .build();
    }
}
