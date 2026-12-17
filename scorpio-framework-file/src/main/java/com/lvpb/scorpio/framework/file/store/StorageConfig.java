package com.lvpb.scorpio.framework.file.store;

import org.jspecify.annotations.Nullable;

/**
 * 存储配置（secret 为 FPC1 密文，FileService 解密后传 SDK）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public record StorageConfig(
        Long id,
        Long tenantId,
        String configName,
        String storageType,
        boolean isDefault,
        boolean enabled,
        @Nullable String endpoint,
        @Nullable String accessKey,
        @Nullable String secretKeyCipher,
        @Nullable String bucketName,
        @Nullable String region,
        @Nullable String basePath,
        @Nullable String domain,
        boolean useHttps,
        @Nullable String maxFileSize,
        @Nullable String allowedTypes,
        int orderNum) {

    /**
     * 存储类型常量（收缩——两值）。
     */
    public static final String TYPE_LOCAL = "local";
    public static final String TYPE_S3 = "s3";
}
