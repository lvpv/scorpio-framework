package com.lvpb.scorpio.framework.file.security;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.exception.FileReason;

import java.nio.file.Path;

/**
 * 本地存储路径安全契约（objectKey 归一化防穿越——系统生成键之外的防御纵深）。
 *
 * @author lvpb
 * @since 2026-12-12
 */
public final class FilePathContract {

    private FilePathContract() {
    }

    /**
     * 在 basePath 下安全解析 bucket/objectKey；归一化后必须仍位于 basePath 内。
     *
     * @param basePath  已绝对化并 normalize 的根
     * @param bucket    桶段
     * @param objectKey 对象键
     * @return 安全目标路径
     */
    public static Path resolveSecure(Path basePath, String bucket, String objectKey) {
        Path resolved = basePath.resolve(bucket).resolve(objectKey).normalize();
        if (!resolved.startsWith(basePath)) {
            throw new FrameworkException(FileReason.FILE_NAME_INVALID);
        }
        return resolved;
    }
}
