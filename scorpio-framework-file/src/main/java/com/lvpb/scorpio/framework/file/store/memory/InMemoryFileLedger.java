package com.lvpb.scorpio.framework.file.store.memory;

import com.lvpb.scorpio.framework.file.spi.FileAccessContext;
import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.store.FileBlob;
import com.lvpb.scorpio.framework.file.store.FileBlobStore;
import com.lvpb.scorpio.framework.file.store.FileDownloadLog;
import com.lvpb.scorpio.framework.file.store.FileDownloadLogStore;
import com.lvpb.scorpio.framework.file.store.FileGrant;
import com.lvpb.scorpio.framework.file.store.FileGrantStore;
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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 进程内台账（ephemeral）。含 Blob 与 Grant。重启即丢。
 *
 * @author lvpb
 */
public class InMemoryFileLedger implements StorageConfigStore, FileMetadataStore, FileUsageStore,
        FileDownloadLogStore, FileUploadSessionStore, FileBlobStore, FileGrantStore {

    private final BlobBooks blobBooks = new BlobBooks();

    private final AtomicLong ids = new AtomicLong(1);
    private final StorageConfig localDefault;
    private final ConcurrentHashMap<String, FileMetadata> files = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, FileBlob> blobs = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<FileGrant> grants = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, FileUsage> usages = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, FileUploadSession> sessions = new ConcurrentHashMap<>();
    private final List<FileDownloadLog> downloads = new ArrayList<>();

    public InMemoryFileLedger() {
        this("./data/file");
    }

    /**
     * @param basePath 本地盘根
     */
    public InMemoryFileLedger(String basePath) {
        this.localDefault = new StorageConfig(
                1L, 0L, "local-default", StorageConfig.TYPE_LOCAL, true, true,
                null, null, null, "local", null, basePath, null, false, null, null, 0);
    }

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
    public Optional<FileBlob> findByDigest(Long tenantId, String sha256, long size) {
        return blobBooks.findByDigest(tenantId, sha256, size);
    }

    @Override
    public Optional<FileBlob> findBlobById(Long id) {
        return blobBooks.findBlobById(id);
    }

    @Override
    public FileBlob insert(FileBlob blob) {
        return blobBooks.insert(blob);
    }

    @Override
    public void adjustRefCount(Long id, int delta) {
        blobBooks.adjustRefCount(id, delta);
    }

    @Override
    public void deleteById(Long id) {
        blobBooks.deleteById(id);
    }

    @Override
    public FileGrant insert(FileGrant grant) {
        long id = grant.id() == null ? ids.getAndIncrement() : grant.id();
        FileGrant stored = new FileGrant(
                id, grant.tenantId(), grant.fileId(), grant.subjectType(), grant.subjectId(),
                grant.action(), grant.expiresAt());
        grants.add(stored);
        return stored;
    }

    @Override
    public boolean hasAction(Long tenantId, String fileId, String subjectType, String subjectId, String action) {
        LocalDateTime now = LocalDateTime.now();
        return grants.stream().anyMatch(row -> tenantId.equals(row.tenantId())
                && eq(fileId, row.fileId())
                && eq(subjectType, row.subjectType())
                && eq(subjectId, row.subjectId())
                && eq(action, row.action())
                && (row.expiresAt() == null || row.expiresAt().isAfter(now)));
    }

    @Override
    public boolean allows(Long tenantId, String fileId, String action, FileAccessContext context, LocalDateTime now) {
        if (context == null) {
            return false;
        }
        if (context.userId() != null && hasAction(tenantId, fileId, FileGrant.SUBJECT_USER,
                String.valueOf(context.userId()), action)) {
            return true;
        }
        for (String role : context.roleKeys()) {
            if (hasAction(tenantId, fileId, FileGrant.SUBJECT_ROLE, role, action)) {
                return true;
            }
        }
        for (String roleId : context.roleIds()) {
            if (hasAction(tenantId, fileId, FileGrant.SUBJECT_ROLE, roleId, action)) {
                return true;
            }
        }
        for (Long orgId : context.orgIds()) {
            if (hasAction(tenantId, fileId, FileGrant.SUBJECT_DEPT, String.valueOf(orgId), action)) {
                return true;
            }
        }
        for (String permission : context.permissions()) {
            if (hasAction(tenantId, fileId, FileGrant.SUBJECT_PERMISSION, permission, action)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public FileMetadata insert(FileMetadata metadata) {
        long id = metadata.id() == null ? ids.getAndIncrement() : metadata.id();
        LocalDateTime now = LocalDateTime.now();
        FileMetadata stored = new FileMetadata(
                id, metadata.tenantId(), metadata.fileId(), metadata.storageConfigId(), metadata.storageType(),
                metadata.bucket(), metadata.objectKey(), metadata.originalName(), metadata.extension(),
                metadata.contentType(), metadata.size(), metadata.checksum(),
                metadata.audience() == null ? FileAudience.PRIVATE : metadata.audience(),
                metadata.role(), metadata.blobId(), metadata.audienceVersion(),
                metadata.ownerType(), metadata.ownerId(), metadata.businessType(), metadata.businessId(),
                metadata.uploaderId(), metadata.groupId(), metadata.expireAt(), metadata.downloadCount(),
                metadata.thumbnailObjectKey(), metadata.deleted(), metadata.deletedTime(),
                metadata.createTime() == null ? now : metadata.createTime(),
                metadata.updateTime() == null ? now : metadata.updateTime());
        files.put(key(stored.tenantId(), stored.fileId()), stored);
        return stored;
    }

    @Override
    public Optional<FileMetadata> findByFileId(Long tenantId, String fileId) {
        return Optional.ofNullable(files.get(key(tenantId, fileId)));
    }

    @Override
    public Optional<FileMetadata> findByFileIdGlobal(String fileId) {
        return files.values().stream().filter(row -> eq(fileId, row.fileId())).findFirst();
    }

    @Override
    public Optional<FileMetadata> findInstantMatch(Long tenantId, String checksum, long size) {
        return files.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && !row.deleted()
                        && eq(checksum, row.checksum()) && row.size() == size)
                .findFirst();
    }

    @Override
    public void updateAudience(Long tenantId, String fileId, FileAudience audience, int audienceVersion) {
        files.computeIfPresent(key(tenantId, fileId),
                (k, row) -> copy(row, audience, audienceVersion, row.downloadCount(), row.deleted(), row.deletedTime()));
    }

    @Override
    public void markDeleted(Long tenantId, String fileId) {
        files.computeIfPresent(key(tenantId, fileId),
                (k, row) -> copy(row, row.audience(), row.audienceVersion(), row.downloadCount(), true, LocalDateTime.now()));
    }

    @Override
    public void incrementDownloadCount(Long tenantId, String fileId) {
        files.computeIfPresent(key(tenantId, fileId),
                (k, row) -> copy(row, row.audience(), row.audienceVersion(), row.downloadCount() + 1,
                        row.deleted(), row.deletedTime()));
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
                .filter(row -> !row.deleted() && row.expireAt() != null && !row.expireAt().isAfter(now))
                .limit(limit)
                .toList();
    }

    @Override
    public List<FileMetadata> pageByOwner(Long tenantId, String ownerType, Long ownerId, int offset, int limit) {
        return files.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && !row.deleted()
                        && eq(ownerType, row.ownerType()) && ownerId.equals(row.ownerId()))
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

    private static FileMetadata copy(FileMetadata row, FileAudience audience, int version, long downloads,
                                     boolean deleted, LocalDateTime deletedTime) {
        return new FileMetadata(
                row.id(), row.tenantId(), row.fileId(), row.storageConfigId(), row.storageType(), row.bucket(),
                row.objectKey(), row.originalName(), row.extension(), row.contentType(), row.size(), row.checksum(),
                audience, row.role(), row.blobId(), version, row.ownerType(), row.ownerId(), row.businessType(),
                row.businessId(), row.uploaderId(), row.groupId(), row.expireAt(), downloads, row.thumbnailObjectKey(),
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

    /**
     * 内容块实现。与配置台账拆开，两边都可以叫 findById。
     */
    public final class BlobBooks {

        public Optional<FileBlob> findByDigest(Long tenantId, String sha256, long size) {
            return blobs.values().stream()
                    .filter(row -> tenantId.equals(row.tenantId())
                            && eq(sha256, row.sha256())
                            && row.size() == size)
                    .findFirst();
        }

        public Optional<FileBlob> findBlobById(Long id) {
            return Optional.ofNullable(blobs.get(id));
        }

        public FileBlob insert(FileBlob blob) {
            long id = blob.id() == null ? ids.getAndIncrement() : blob.id();
            FileBlob stored = new FileBlob(
                    id, blob.tenantId(), blob.sha256(), blob.size(), blob.storageConfigId(), blob.storageType(),
                    blob.bucket(), blob.objectKey(), blob.refCount(),
                    blob.createTime() == null ? LocalDateTime.now() : blob.createTime());
            blobs.put(id, stored);
            return stored;
        }

        public void adjustRefCount(Long id, int delta) {
            blobs.computeIfPresent(id, (k, row) -> new FileBlob(
                    row.id(), row.tenantId(), row.sha256(), row.size(), row.storageConfigId(), row.storageType(),
                    row.bucket(), row.objectKey(), Math.max(0, row.refCount() + delta), row.createTime()));
        }

        public void deleteById(Long id) {
            blobs.remove(id);
        }
    }

    @Override
    public List<FileGrant> listByFileId(Long tenantId, String fileId) {
        LocalDateTime now = LocalDateTime.now();
        return grants.stream()
                .filter(row -> tenantId.equals(row.tenantId()) && eq(fileId, row.fileId())
                        && (row.expiresAt() == null || row.expiresAt().isAfter(now)))
                .toList();
    }
}
