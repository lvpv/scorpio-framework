package com.lvpb.scorpio.framework.file.service;

import org.jspecify.annotations.Nullable;

/**
 * path/object/transfer 档 {@link FileService#put} 结果。业务表默认存 {@link #url()}。
 *
 * @param url          完整访问 URL；私有对象存储可为 null
 * @param objectKey    相对对象键（可重启寻址）
 * @param storageType  local / s3
 * @param size         字节数
 * @param contentType  MIME
 * @param originalName 原始文件名
 * @author lvpb
 * @since 2026-12-13
 */
public record FilePutResult(
        @Nullable String url,
        String objectKey,
        String storageType,
        long size,
        String contentType,
        String originalName) {
}
