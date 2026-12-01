package com.lvpb.scorpio.example.genericfile;

import com.lvpb.scorpio.framework.file.store.FileDownloadLog;
import com.lvpb.scorpio.framework.file.store.FileDownloadLogStore;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileMetadataStore;
import com.lvpb.scorpio.framework.file.store.FileUploadSession;
import com.lvpb.scorpio.framework.file.store.FileUploadSessionStore;
import com.lvpb.scorpio.framework.file.store.FileUsage;
import com.lvpb.scorpio.framework.file.store.FileUsageStore;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import com.lvpb.scorpio.framework.file.store.StorageConfigStore;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 内存五 Store（验证上传/下载协议；表结构归 L2）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MemoryFileLedger implements FileMetadataStore, StorageConfigStore, FileUsageStore,
        FileDownloadLogStore, FileUploadSessionStore {

    private final AtomicLong ids = new AtomicLong(1);
    private final Map<String, FileMetadata> metadataByFileId = new ConcurrentHashMap<>();
    private final List<StorageConfig> configs = new CopyOnWriteArrayList<>();
    private final Map<String, FileUsage> usages = new ConcurrentHashMap<>();
    private final List<FileDownloadLog> downloads = new CopyOnWriteArrayList<>();
    private final Map<String, FileUploadSession> sessions = new ConcurrentHashMap<>();

    /**
     * @param localPath 本地存储根
     */
    public MemoryFileLedger(
            @Value("${scorpio.file.local-storage-path:${java.io.tmpdir}/scorpio-generic-file}")
            String localPath) {
        configs.add(new StorageConfig(1L, 1L, "local-default", StorageConfig.TYPE_LOCAL,
                true, true, null, null, null, "scorpio-file", null, localPath, null, true,
                null, null, 0));
    }

    /**
     * 消解双接口同名 default（元数据 / 配置 Store 各有 markChanged）。
     */
    @Override
    public void markChanged() {
        // 内存实现无缓存
    }

    // ---- StorageConfigStore ----

    @Override
    public Optional<StorageConfig> findById(Long id) {
        return configs.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    @Override
    public Optional<StorageConfig> findDefault() {
        return configs.stream().filter(c -> c.enabled() && c.isDefault()).findFirst();
    }

    @Override
    public List<StorageConfig> listEnabled() {
        return configs.stream().filter(StorageConfig::enabled).toList();
    }

    // ---- FileMetadataStore ----

    @Override
    public FileMetadata insert(FileMetadata metadata) {
        long id = ids.getAndIncrement();
        FileMetadata saved = new FileMetadata(id, metadata.tenantId(), metadata.fileId(),
                metadata.storageConfigId(), metadata.storageType(), metadata.bucket(),
                metadata.objectKey(), metadata.originalName(), metadata.extension(),
                metadata.contentType(), metadata.size(), metadata.checksum(), metadata.visibility(),
                metadata.ownerType(), metadata.ownerId(), metadata.businessType(),
                metadata.businessId(), metadata.uploaderId(), metadata.groupId(),
                metadata.expireAt(), metadata.downloadCount(), metadata.thumbnailObjectKey(),
                metadata.deleted(), metadata.deletedTime(), metadata.createTime(),
                metadata.updateTime());
        metadataByFileId.put(key(saved.tenantId(), saved.fileId()), saved);
        return saved;
    }

    @Override
    public Optional<FileMetadata> findByFileId(Long tenantId, String fileId) {
        return Optional.ofNullable(metadataByFileId.get(key(tenantId, fileId)));
    }

    @Override
    public Optional<FileMetadata> findInstantMatch(Long tenantId, String businessType,
                                                   String businessId, String checksum, long size) {
        return metadataByFileId.values().stream()
                .filter(m -> !m.deleted())
                .filter(m -> tenantId.equals(m.tenantId()))
                .filter(m -> businessType.equals(m.businessType()))
                .filter(m -> businessId == null ? m.businessId() == null : businessId.equals(m.businessId()))
                .filter(m -> checksum.equals(m.checksum()) && m.size() == size)
                .findFirst();
    }

    @Override
    public void markDeleted(Long tenantId, String fileId) {
        findByFileId(tenantId, fileId).ifPresent(m -> metadataByFileId.put(key(tenantId, fileId),
                new FileMetadata(m.id(), m.tenantId(), m.fileId(), m.storageConfigId(), m.storageType(),
                        m.bucket(), m.objectKey(), m.originalName(), m.extension(), m.contentType(),
                        m.size(), m.checksum(), m.visibility(), m.ownerType(), m.ownerId(),
                        m.businessType(), m.businessId(), m.uploaderId(), m.groupId(), m.expireAt(),
                        m.downloadCount(), m.thumbnailObjectKey(), true, LocalDateTime.now(),
                        m.createTime(), LocalDateTime.now())));
    }

    @Override
    public void incrementDownloadCount(Long tenantId, String fileId) {
        findByFileId(tenantId, fileId).ifPresent(m -> metadataByFileId.put(key(tenantId, fileId),
                new FileMetadata(m.id(), m.tenantId(), m.fileId(), m.storageConfigId(), m.storageType(),
                        m.bucket(), m.objectKey(), m.originalName(), m.extension(), m.contentType(),
                        m.size(), m.checksum(), m.visibility(), m.ownerType(), m.ownerId(),
                        m.businessType(), m.businessId(), m.uploaderId(), m.groupId(), m.expireAt(),
                        m.downloadCount() + 1, m.thumbnailObjectKey(), m.deleted(), m.deletedTime(),
                        m.createTime(), LocalDateTime.now())));
    }

    @Override
    public List<FileMetadata> listGraceExpired(LocalDateTime before, int limit) {
        return metadataByFileId.values().stream()
                .filter(FileMetadata::deleted)
                .filter(m -> m.deletedTime() != null && m.deletedTime().isBefore(before))
                .limit(limit)
                .toList();
    }

    @Override
    public long countActiveReferences(Long tenantId, String objectKey) {
        return metadataByFileId.values().stream()
                .filter(m -> !m.deleted())
                .filter(m -> tenantId.equals(m.tenantId()) && objectKey.equals(m.objectKey()))
                .count();
    }

    @Override
    public void deletePhysical(Long tenantId, String fileId) {
        metadataByFileId.remove(key(tenantId, fileId));
    }

    @Override
    public List<FileMetadata> listExpired(LocalDateTime now, int limit) {
        return metadataByFileId.values().stream()
                .filter(m -> !m.deleted())
                .filter(m -> m.expireAt() != null && m.expireAt().isBefore(now))
                .limit(limit)
                .toList();
    }

    @Override
    public List<FileMetadata> pageByOwner(Long tenantId, String ownerType, Long ownerId,
                                          int offset, int limit) {
        return metadataByFileId.values().stream()
                .filter(m -> !m.deleted())
                .filter(m -> tenantId.equals(m.tenantId()))
                .filter(m -> ownerType.equals(m.ownerType()) && ownerId.equals(m.ownerId()))
                .sorted(Comparator.comparing(FileMetadata::createTime).reversed())
                .skip(offset)
                .limit(limit)
                .toList();
    }

    // ---- FileUsageStore ----

    @Override
    public void increment(Long tenantId, String ownerType, Long ownerId, long bytes) {
        String k = usageKey(tenantId, ownerType, ownerId);
        usages.compute(k, (key, old) -> {
            long used = old == null ? 0L : old.usedBytes();
            long count = old == null ? 0L : old.fileCount();
            return new FileUsage(tenantId, ownerType, ownerId, used + bytes, count + 1,
                    LocalDateTime.now());
        });
    }

    @Override
    public void decrement(Long tenantId, String ownerType, Long ownerId, long bytes) {
        String k = usageKey(tenantId, ownerType, ownerId);
        usages.computeIfPresent(k, (key, old) -> new FileUsage(tenantId, ownerType, ownerId,
                Math.max(0, old.usedBytes() - bytes), Math.max(0, old.fileCount() - 1),
                LocalDateTime.now()));
    }

    @Override
    public Optional<FileUsage> find(Long tenantId, String ownerType, Long ownerId) {
        return Optional.ofNullable(usages.get(usageKey(tenantId, ownerType, ownerId)));
    }

    @Override
    public List<FileUsage> listByTenantAndType(Long tenantId, String ownerType) {
        return usages.values().stream()
                .filter(u -> tenantId.equals(u.tenantId()) && ownerType.equals(u.ownerType()))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    @Override
    public Optional<String> tenantQuota(Long tenantId) {
        return Optional.empty();
    }

    // ---- FileDownloadLogStore ----

    @Override
    public void append(FileDownloadLog log) {
        downloads.add(log);
    }

    @Override
    public int cleanExpired(LocalDateTime before, int limit) {
        List<FileDownloadLog> doomed = downloads.stream()
                .filter(l -> l.downloadTime() != null && l.downloadTime().isBefore(before))
                .limit(limit)
                .toList();
        downloads.removeAll(doomed);
        return doomed.size();
    }

    // ---- FileUploadSessionStore ----

    @Override
    public FileUploadSession insert(FileUploadSession session) {
        sessions.put(session.uploadId(), session);
        return session;
    }

    @Override
    public Optional<FileUploadSession> findByUploadId(String uploadId) {
        return Optional.ofNullable(sessions.get(uploadId));
    }

    @Override
    public void recordPart(String uploadId, int partNumber) {
        // 探针不覆盖分片
    }

    @Override
    public void markPaused(String uploadId) {
    }

    @Override
    public void markResumed(String uploadId) {
    }

    @Override
    public void deleteByUploadId(String uploadId) {
        sessions.remove(uploadId);
    }

    @Override
    public List<FileUploadSession> listRecyclable(LocalDateTime activeDeadline,
                                                  LocalDateTime pausedDeadline, int limit) {
        return List.of();
    }

    private static String key(Long tenantId, String fileId) {
        return tenantId + ":" + fileId;
    }

    private static String usageKey(Long tenantId, String ownerType, Long ownerId) {
        return tenantId + ":" + ownerType + ":" + ownerId;
    }
}
