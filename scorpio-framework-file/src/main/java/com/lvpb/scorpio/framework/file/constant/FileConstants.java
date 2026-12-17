package com.lvpb.scorpio.framework.file.constant;

/**
 * file 模块常量（key 空间与协议契约的单一事实源）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class FileConstants {

    /**
     * 配置前缀
     */
    public static final String CONFIG_PREFIX = "scorpio.file";

    /**
     * owner_type=TENANT 时的 owner_id 固定值（租户总量行——usage 聚合表）
     */
    public static final long TENANT_OWNER_ID = 0L;

    /**
     * local 存储分片临时目录名（{basePath}/.multipart/{uploadId}/）
     */
    public static final String MULTIPART_DIR = ".multipart";

    /**
     * 预签名 HMAC 的密钥派生盐（local 回落 URL 签名）
     */
    public static final String PRESIGN_HMAC_SALT = "scorpio.file.presign";

    private FileConstants() {
    }
}
