package com.lvpb.scorpio.framework.file.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 分片上传会话（31 号 Q7——双态 ACTIVE/PAUSED + 持久化修 forge 内存丢失）。
 *
 * @author lvpb
 */
public record FileUploadSession(
        Long id,
        String uploadId,
        Long tenantId,
        Long storageConfigId,
        String bucket,
        String objectKey,
        String originalName,
        String contentType,
        long totalSize,
        int totalParts,
        String receivedParts,
        String status,
        @Nullable String businessParamsJson,
        @Nullable LocalDateTime lastActiveTime,
        @Nullable LocalDateTime pausedTime,
        LocalDateTime expireAt,
        LocalDateTime createTime) {

    /**
     * 会话状态双态（Q7——ACTIVE 30 分钟失联回收/PAUSED 7 天保留）。
     */
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_PAUSED = "PAUSED";
}
