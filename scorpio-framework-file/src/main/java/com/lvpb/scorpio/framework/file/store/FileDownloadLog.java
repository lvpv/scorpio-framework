package com.lvpb.scorpio.framework.file.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 文件下载日志行（31 号 Q9——append-only，只记内容离站[DOWNLOAD]与按配置的记名单命中）。
 *
 * @author lvpb
 */
public record FileDownloadLog(
        Long id,
        Long tenantId,
        @Nullable Long userId,
        @Nullable String username,
        String fileId,
        String fileName,
        long fileSize,
        String source,
        String purpose,
        @Nullable String requestPath,
        @Nullable String clientIp,
        @Nullable String userAgent,
        @Nullable String requestId,
        @Nullable String traceId,
        LocalDateTime downloadTime) {

    /**
     * source 常量（下载来源五值）。
     */
    public static final String SOURCE_FILE = "FILE";
    public static final String SOURCE_EXPORT = "EXPORT";
    public static final String SOURCE_PREVIEW = "PREVIEW";
    public static final String SOURCE_OPENAPI = "OPENAPI";
    public static final String SOURCE_PRESIGNED = "PRESIGNED";
}
