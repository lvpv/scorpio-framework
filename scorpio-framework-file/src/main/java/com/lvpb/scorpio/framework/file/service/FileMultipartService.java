package com.lvpb.scorpio.framework.file.service;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileMetadataStore;
import com.lvpb.scorpio.framework.file.store.FileUploadSession;
import com.lvpb.scorpio.framework.file.store.FileUploadSessionStore;
import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import com.lvpb.scorpio.framework.file.store.StorageConfigStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 分片上传服务（31 号 Q7——会话双态 + pause/resume/abort 三显式 API）。
 *
 * @author lvpb
 */
@Slf4j
public class FileMultipartService {

    private final FileUploadSessionStore sessionStore;
    private final FileMetadataStore metadataStore;
    private final StorageConfigStore configStore;
    private final FileService fileService;
    private final ScorpioFileProperties properties;

    /**
     * 构造注入。
     *
     * @param sessionStore 会话 Store
     * @param metadataStore 元数据 Store
     * @param configStore  存储配置 Store
     * @param fileService  文件服务（complete 后元数据编排复用）
     * @param properties   配置面
     */
    public FileMultipartService(@Nullable FileUploadSessionStore sessionStore,
                                @Nullable FileMetadataStore metadataStore,
                                @Nullable StorageConfigStore configStore,
                                FileService fileService,
                                ScorpioFileProperties properties) {
        this.sessionStore = sessionStore;
        this.metadataStore = metadataStore;
        this.configStore = configStore;
        this.fileService = fileService;
        this.properties = properties;
    }

    /**
     * 发起分片上传（会话登记 + 存储侧 init）。
     *
     * @param config      存储配置
     * @param bucket      桶
     * @param objectKey   对象键
     * @param originalName 原始名
     * @param contentType MIME
     * @param totalSize   总大小
     * @param totalParts  总片数
     * @param tenantId    租户
     * @return uploadId
     */
    public String init(StorageConfig config, String bucket, String objectKey, String originalName,
                       String contentType, long totalSize, int totalParts, Long tenantId,
                       @Nullable String businessParamsJson) {
        ObjectStorage storage = storageOf(config);
        String uploadId = storage.initMultipart(bucket, objectKey);
        sessionStore.insert(new FileUploadSession(null, uploadId, tenantId, config.id(),
                bucket, objectKey, originalName, contentType, totalSize, totalParts,
                "", FileUploadSession.STATUS_ACTIVE, businessParamsJson,
                LocalDateTime.now(), null,
                LocalDateTime.now().plus(properties.getMultipart().getActiveTimeout()), null));
        return uploadId;
    }

    /**
     * 上传分片（会话 touch + 存储侧 part）。
     *
     * @return 分片 ETag
     */
    public String uploadPart(String uploadId, int partNumber, InputStream part, long partSize) {
        FileUploadSession session = requireSession(uploadId);
        if (FileUploadSession.STATUS_PAUSED.equals(session.status())) {
            // 暂停态收到分片——自动恢复（客户端直传未调 resume 的容错）
            sessionStore.markResumed(uploadId);
        }
        ObjectStorage storage = storageOf(session);
        String eTag = storage.uploadPart(session.bucket(), session.objectKey(), uploadId,
                partNumber, part, partSize);
        sessionStore.recordPart(uploadId, partNumber);
        return eTag;
    }

    /**
     * 暂停（Q7 显式——不受 30 分钟约束，7 天保留）。
     */
    public void pause(String uploadId) {
        requireSession(uploadId);
        sessionStore.markPaused(uploadId);
    }

    /**
     * 恢复（Q7 显式——30 分钟窗重置 + 返回已收分片号供客户端补缺）。
     *
     * @return 已收分片号列表
     */
    public List<Integer> resume(String uploadId) {
        FileUploadSession session = requireSession(uploadId);
        sessionStore.markResumed(uploadId);
        return parseReceived(session.receivedParts());
    }

    /**
     * 完成（存储侧合并 + 会话终结——元数据归 FileService.completeMultipart 后续编排）。
     */
    public void complete(String uploadId, List<String> partETags) {
        FileUploadSession session = requireSession(uploadId);
        ObjectStorage storage = storageOf(session);
        storage.completeMultipart(session.bucket(), session.objectKey(), uploadId, partETags);
        sessionStore.deleteByUploadId(uploadId);
    }

    /**
     * 放弃（显式——即时清理不进宽限）。
     */
    public void abort(String uploadId) {
        FileUploadSession session = requireSession(uploadId);
        ObjectStorage storage = storageOf(session);
        storage.abortMultipart(session.bucket(), session.objectKey(), uploadId);
        sessionStore.deleteByUploadId(uploadId);
    }

    // ==================== 清理（Q8 回收——轻线程调） ====================

    /**
     * 回收一轮（ACTIVE 超时/PAUSED 超保留——Q7 分层语义）。
     *
     * @return 回收条数
     */
    public int recycleRound() {
        LocalDateTime now = LocalDateTime.now();
        List<FileUploadSession> recyclable = sessionStore.listRecyclable(
                now.minus(properties.getMultipart().getActiveTimeout()),
                now.minus(properties.getMultipart().getPausedRetention()),
                100);
        int recycled = 0;
        for (FileUploadSession session : recyclable) {
            try {
                ObjectStorage storage = storageOf(session);
                storage.abortMultipart(session.bucket(), session.objectKey(), session.uploadId());
                sessionStore.deleteByUploadId(session.uploadId());
                recycled++;
            } catch (Exception e) {
                log.warn("[scorpio][file] 分片会话回收失败（uploadId: {}——下一轮重试）: {}",
                        session.uploadId(), e.getMessage());
            }
        }
        return recycled;
    }

    // ==================== 内部 ====================

    private FileUploadSession requireSession(String uploadId) {
        return sessionStore.findByUploadId(uploadId)
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_UPLOAD_SESSION_NOT_FOUND));
    }

    private ObjectStorage storageOf(FileUploadSession session) {
        return configStore.findById(session.storageConfigId())
                .map(fileService::storageOfById)
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
    }

    private ObjectStorage storageOf(StorageConfig config) {
        return fileService.storageOfById(config);
    }

    private List<Integer> parseReceived(@Nullable String receivedParts) {
        if (ObjectUtil.isNull(receivedParts) || receivedParts.isBlank()) {
            return List.of();
        }
        return Arrays.stream(receivedParts.split(","))
                .filter(s -> !s.isBlank())
                .map(Integer::parseInt)
                .toList();
    }
}
