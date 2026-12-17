package com.lvpb.scorpio.framework.file.storage;

import java.util.Objects;
import java.util.UUID;

import com.lvpb.scorpio.framework.file.constant.FileConstants;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.security.FilePathContract;
import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.util.StringUtils;

/**
 * 本地文件存储（分片目录+临时原子移动+会话持久化）。
 *
 * <p><b>路径安全</b>：objectKey 系统生成（{@code {basePath}/{yyyyMM}/{uuid}.{ext}}）
 * 永不含原始文件名——路径穿越在源头免疫；写入一律 temp+atomic move（旧平台精华）。
 * <b>presign 不支持</b>（语义事实）——FileService 编排 HMAC 回落。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class LocalObjectStorage implements ObjectStorage {

    private Path basePath;

    /**
     * 构造（无参——basePath 经 init 注入）。
     */
    public LocalObjectStorage() {
    }

    /**
     * 返回存储类型。
     *
     * @return 文本
     */
    @Override
    public String storageType() {
        return StorageConfig.TYPE_LOCAL;
    }

    /**
     * init。
     *
     * @param config 配置
     */
    @Override
    public void init(StorageConfig config) {
        // normalize+toAbsolutePath：相对 basePath 与 resolve 后的 normalize 形态对齐——
        // 否则 startsWith 前缀判定误报穿越（实测坑：./ 前缀在 resolve().normalize() 后被剥离）
        this.basePath = Paths.get((!StringUtils.hasText(config.basePath()) ? "./data/file" : config.basePath()))
                .toAbsolutePath().normalize();
        try {
            Files.createDirectories(basePath);
        } catch (IOException e) {
            throw new IllegalStateException("本地存储目录创建失败: " + e.getMessage(), e);
        }
    }

    /**
     * 上传。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param stream 流
     * @param size 大小
     * @param contentType 内容类型
     */
    @Override
    public void upload(String bucket, String objectKey, InputStream stream, long size, String contentType) {
        Path target = resolveSecure(bucket, objectKey);
        Path temp = target.resolveSibling(target.getFileName() + ".tmp-" + UUID.randomUUID().toString().replace("-", ""));
        try {
            Files.createDirectories(target.getParent());
            Files.copy(stream, temp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            deleteRecursively(temp);
            throw new IllegalStateException("本地存储写入失败: " + e.getMessage(), e);
        }
    }

    /**
     * 返回下载。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @return 结果
     */
    @Override
    public InputStream download(String bucket, String objectKey) {
        try {
            return Files.newInputStream(resolveSecure(bucket, objectKey));
        } catch (IOException e) {
            throw new FrameworkException(FileReason.FILE_NOT_FOUND);
        }
    }

    /**
     * 删除。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     */
    @Override
    public void delete(String bucket, String objectKey) {
        deleteRecursively(resolveSecure(bucket, objectKey));
    }

    /**
     * 生成预签名地址。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param ttl 存活时间
     * @return 文本
     */
    @Override
    public String presign(String bucket, String objectKey, Duration ttl) {
        // 语义事实：本地文件系统无身份委派机制——FileService 编排层 HMAC 回落
        throw new FrameworkException(FileReason.FILE_PRESIGN_INVALID);
    }

    /**
     * 是否支持预签名。
     *
     * @return 是否满足
     */
    @Override
    public boolean supportsPresign() {
        return false;
    }

    /**
     * 探测存储能否连通。
     *
     * @param config 配置
     * @return 是否满足
     */
    @Override
    public boolean testConnection(StorageConfig config) {
        try {
            Path probe = Paths.get((!StringUtils.hasText(config.basePath()) ? "./data/file" : config.basePath()));
            Files.createDirectories(probe);
            return Files.isDirectory(probe) && Files.isWritable(probe);
        } catch (Exception e) {
            return false;
        }
    }

    // ==================== 分片（目录形态） ====================

    /**
     * 初始化分片上传。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @return 文本
     */
    @Override
    public String initMultipart(String bucket, String objectKey) {
        String uploadId = UUID.randomUUID().toString().replace("-", "");
        try {
            Files.createDirectories(multipartDir(uploadId));
        } catch (IOException e) {
            throw new IllegalStateException("分片目录创建失败: " + e.getMessage(), e);
        }
        return uploadId;
    }

    /**
     * 返回上传分片。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param uploadId 上传标识
     * @param partNumber 分片序号
     * @param part 分片
     * @param partSize 分片大小
     * @return 文本
     */
    @Override
    public String uploadPart(String bucket, String objectKey, String uploadId,
                             int partNumber, InputStream part, long partSize) {
        Path partFile = multipartDir(uploadId).resolve(partNumber + ".part");
        try {
            Files.copy(part, partFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("分片写入失败#" + partNumber + ": " + e.getMessage(), e);
        }
        return String.valueOf(partNumber);
    }

    /**
     * 完成分片。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param uploadId 上传标识
     * @param partETags 分片ETags
     */
    @Override
    public void completeMultipart(String bucket, String objectKey, String uploadId, List<String> partETags) {
        Path target = resolveSecure(bucket, objectKey);
        Path temp = target.resolveSibling(target.getFileName() + ".tmp-" + uploadId);
        Path dir = multipartDir(uploadId);
        try {
            Files.createDirectories(target.getParent());
            // 按序号拼接（partETags 是序号占位——排序目录内 .part 文件保证顺序）
            List<Path> parts;
            try (var stream = Files.list(dir)) {
                parts = stream.filter(p -> p.getFileName().toString().endsWith(".part"))
                        .sorted(Comparator.comparingInt(p -> Integer.parseInt(
                                p.getFileName().toString().replace(".part", ""))))
                        .toList();
            }
            if (parts.size() != partETags.size()) {
                throw new FrameworkException(FileReason.FILE_PARTS_INCOMPLETE);
            }
            try (var out = Files.newOutputStream(temp)) {
                for (Path part : parts) {
                    Files.copy(part, out);
                }
            }
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            deleteRecursively(dir);
        } catch (FrameworkException e) {
            throw e;
        } catch (IOException e) {
            deleteRecursively(temp);
            throw new IllegalStateException("分片合并失败: " + e.getMessage(), e);
        }
    }

    /**
     * abort分片。
     *
     * @param bucket 桶
     * @param objectKey 对象键
     * @param uploadId 上传标识
     */
    @Override
    public void abortMultipart(String bucket, String objectKey, String uploadId) {
        deleteRecursively(multipartDir(uploadId));
    }

    // ==================== 内部 ====================

    /**
     * 安全路径解析（objectKey 归一化防穿越——系统生成键之外的防御纵深）。
     */
    private Path resolveSecure(String bucket, String objectKey) {
        return FilePathContract.resolveSecure(basePath, bucket, objectKey);
    }

    private Path multipartDir(String uploadId) {
        return basePath.resolve(FileConstants.MULTIPART_DIR).resolve(uploadId);
    }

    private static void deleteRecursively(Path path) {
        if (Objects.isNull(path) || !Files.exists(path)) {
            return;
        }
        try {
            if (Files.isDirectory(path)) {
                try (var stream = Files.walk(path)) {
                    stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException ignored) {
                        }
                    });
                }
            } else {
                Files.deleteIfExists(path);
            }
        } catch (IOException ignored) {
        }
    }
}
