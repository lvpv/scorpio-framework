package com.lvpb.scorpio.framework.file.store.memory;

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
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 文件五 Store 的进程内实现。业务未提供 JDBC 台账时作为合理默认，重启即丢。
 *
 * @author lvpb
 */
public class InMemoryFileLedger implements StorageConfigStore, FileMetadataStore, FileUsageStore,
        FileDownloadLogStore, FileUploadSessionStore {

    private final AtomicLong ids = new AtomicLong(1);
    private final StorageConfig localDefault = new StorageConfig(
            1L, 0L, "local-default", StorageConfig.TYPE_LOCAL, true, true,
            null, null, null, "local", null, "./data/file", null, false, null, null, 0);
    private final ConcurrentHashMap<String, FileMetadata> files = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, FileUsage> usages = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, FileUploadSession> sessions = new ConcurrentHashMap<>();
    private final List<FileDownloadLog> downloads = new ArrayList<>();

    @Override
    public Optional<StorageConfig> findById(Long id) {
        return localDefault.id().equals(id) ? Optional.of(localDefault) : Optional.empty();
    }

    @Override
    public Optional<StorageConfig> findDefault() {
        return Optional.of(localDefault);
    }

    @Override
    public List<StorageConfig> listEnabled() {
        return List.of(localDefault);
    }

    @Override
    public void markChanged() {
    }

    @Override
    public FileMetadata insert(FileMetadata metadata) {
        long id = metadata.id() == null ? ids.getAndIncrement() : metadata.id();
        FileMetadata stored = new FileMetadata(
                id, metadata.tenantId(), metadata.fileId(), metadata.storageConfigId(),
                metadata.storageType(), metadata.bucket(), metadata.objectKey(), metadata.originalName(),
                metadata.extension(), metadata.contentType(), metadata.size(), metadata.checksum(),
                metadata.visibility(), metadata.ownerType(), metadata.ownerId(), metadata.businessType(),
                metadata.businessId(), metadata.uploaderId(), metadata.groupId(), metadata.expireAt(),
                metadata.downloadCount(), metadata.thumbnailObjectKey(), metadata.deleted(),
                metadata.deletedTime(), metadata.createTime(), metadata.updateTime());
        files.put(key(stored.tenantId(), stored.fileId()), stored);
        return stored;
    }

    @Override
    public Optional<FileMetadata> findByFileId(Long tenantId, String fileId) {
        return Optional.ofNullable(files.get(key(tenantId, fileId)));
    }

    @Override
    public Optional<FileMetadata> findInstantMatch(Long tenantId, String businessType,
                                                   String businessId, String checksum, long size) {
        return files.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && !row.deleted()
                        && eq(businessType, row.businessType()) && eq(businessId, row.businessId())
                        && eq(checksum, row.checksum()) && row.size() == size)
                .findFirst();
    }

    @Override
    public void markDeleted(Long tenantId, String fileId) {
        files.computeIfPresent(key(tenantId, fileId), (k, row) -> copy(row, row.downloadCount(), true, LocalDateTime.now()));
    }

    @Override
    public void incrementDownloadCount(Long tenantId, String fileId) {
        files.computeIfPresent(key(tenantId, fileId),
                (k, row) -> copy(row, row.downloadCount() + 1, row.deleted(), row.deletedTime()));
    }

    @Override
    public List<FileMetadata> listGraceExpired(LocalDateTime before, int limit) {
        return files.values().stream()
                .filter(row -> row.deleted() && row.deletedTime() != null && row.deletedTime().isBefore(before))
                .limit(limit)
                .toList();
    }

    @Override
    public long countActiveReferences(Long tenantId, String objectKey) {
        return files.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && !row.deleted() && eq(objectKey, row.objectKey()))
                .count();
    }

    @Override
    public void deletePhysical(Long tenantId, String fileId) {
        files.remove(key(tenantId, fileId));
    }

    @Override
    public List<FileMetadata> listExpired(LocalDateTime now, int limit) {
        return files.values().stream()
                .filter(row -> row.expireAt() != null && !row.expireAt().isAfter(now))
                .limit(limit)
                .toList();
    }

    @Override
    public List<FileMetadata> pageByOwner(Long tenantId, String ownerType, Long ownerId, int offset, int limit) {
        return files.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && eq(ownerType, row.ownerType())
                        && ownerId.equals(row.ownerId()))
                .skip(Math.max(offset, 0))
                .limit(limit)
                .toList();
    }

    @Override
    public void increment(Long tenantId, String ownerType, Long ownerId, long bytes) {
        usages.compute(usageKey(tenantId, ownerType, ownerId), (k, row) -> row == null
                ? new FileUsage(tenantId, ownerType, ownerId, Math.max(bytes, 0), 1, LocalDateTime.now())
                : new FileUsage(tenantId, ownerType, ownerId, row.usedBytes() + bytes,
                row.fileCount() + 1, LocalDateTime.now()));
    }

    @Override
    public void decrement(Long tenantId, String ownerType, Long ownerId, long bytes) {
        usages.computeIfPresent(usageKey(tenantId, ownerType, ownerId), (k, row) -> new FileUsage(
                tenantId, ownerType, ownerId, Math.max(0, row.usedBytes() - bytes),
                Math.max(0, row.fileCount() - 1), LocalDateTime.now()));
    }

    @Override
    public Optional<FileUsage> find(Long tenantId, String ownerType, Long ownerId) {
        return Optional.ofNullable(usages.get(usageKey(tenantId, ownerType, ownerId)));
    }

    @Override
    public List<FileUsage> listByTenantAndType(Long tenantId, String ownerType) {
        return usages.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && eq(ownerType, row.ownerType()))
                .toList();
    }

    @Override
    public Optional<String> tenantQuota(Long tenantId) {
        return Optional.empty();
    }

    @Override
    public synchronized void append(FileDownloadLog log) {
        downloads.add(log);
    }

    @Override
    public synchronized int cleanExpired(LocalDateTime before, int limit) {
        int removed = 0;
        var it = downloads.iterator();
        while (it.hasNext() && removed < limit) {
            FileDownloadLog row = it.next();
            if (row.downloadTime() != null && row.downloadTime().isBefore(before)) {
                it.remove();
                removed++;
            }
        }
        return removed;
    }

    @Override
    public FileUploadSession insert(FileUploadSession session) {
        long id = session.id() == null ? ids.getAndIncrement() : session.id();
        FileUploadSession stored = new FileUploadSession(
                id, session.uploadId(), session.tenantId(), session.storageConfigId(), session.bucket(),
                session.objectKey(), session.originalName(), session.contentType(), session.totalSize(),
                session.totalParts(), session.receivedParts(), session.status(), session.businessParamsJson(),
                session.lastActiveTime(), session.pausedTime(), session.expireAt(), session.createTime());
        sessions.put(stored.uploadId(), stored);
        return stored;
    }

    @Override
    public Optional<FileUploadSession> findByUploadId(String uploadId) {
        return Optional.ofNullable(sessions.get(uploadId));
    }

    @Override
    public void recordPart(String uploadId, int partNumber) {
        sessions.computeIfPresent(uploadId, (k, row) -> copySession(row, row.receivedParts() + "," + partNumber,
                row.status(), LocalDateTime.now(), row.pausedTime()));
    }

    @Override
    public void markPaused(String uploadId) {
        sessions.computeIfPresent(uploadId, (k, row) -> copySession(row, row.receivedParts(),
                FileUploadSession.STATUS_PAUSED, row.lastActiveTime(), LocalDateTime.now()));
    }

    @Override
    public void markResumed(String uploadId) {
        sessions.computeIfPresent(uploadId, (k, row) -> copySession(row, row.receivedParts(),
                FileUploadSession.STATUS_ACTIVE, LocalDateTime.now(), null));
    }

    @Override
    public void deleteByUploadId(String uploadId) {
        sessions.remove(uploadId);
    }

    @Override
    public List<FileUploadSession> listRecyclable(LocalDateTime activeDeadline, LocalDateTime pausedDeadline, int limit) {
        return sessions.values().stream()
                .filter(row -> (FileUploadSession.STATUS_ACTIVE.equals(row.status())
                        && row.lastActiveTime() != null && row.lastActiveTime().isBefore(activeDeadline))
                        || (FileUploadSession.STATUS_PAUSED.equals(row.status())
                        && row.pausedTime() != null && row.pausedTime().isBefore(pausedDeadline)))
                .limit(limit)
                .toList();
    }

    private static FileMetadata copy(FileMetadata row, long downloads, boolean deleted, LocalDateTime deletedTime) {
        return new FileMetadata(
                row.id(), row.tenantId(), row.fileId(), row.storageConfigId(), row.storageType(), row.bucket(),
                row.objectKey(), row.originalName(), row.extension(), row.contentType(), row.size(), row.checksum(),
                row.visibility(), row.ownerType(), row.ownerId(), row.businessType(), row.businessId(),
                row.uploaderId(), row.groupId(), row.expireAt(), downloads, row.thumbnailObjectKey(),
                deleted, deletedTime, row.createTime(), LocalDateTime.now());
    }

    private static FileUploadSession copySession(FileUploadSession row, String parts, String status,
                                                 LocalDateTime lastActive, LocalDateTime paused) {
        return new FileUploadSession(
                row.id(), row.uploadId(), row.tenantId(), row.storageConfigId(), row.bucket(), row.objectKey(),
                row.originalName(), row.contentType(), row.totalSize(), row.totalParts(), parts, status,
                row.businessParamsJson(), lastActive, paused, row.expireAt(), row.createTime());
    }

    private static String key(Long tenantId, String fileId) {
        return tenantId + ":" + fileId;
    }

    private static String usageKey(Long tenantId, String ownerType, Long ownerId) {
        return tenantId + ":" + ownerType + ":" + ownerId;
    }

    private static boolean eq(String left, String right) {
        return left == null ? right == null : left.equals(right);
    }
}
