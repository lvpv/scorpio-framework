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
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 进程内台账（ephemeral）。含 Blob 与 Grant。重启即丢。
 *
 * @author lvpb
 * @since 2026-12-03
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

    /**
     * 入Memory文件Ledger。
     */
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

    /**
     * 返回查找按标识。
     *
     * @param id 标识
     * @return 结果
     */
    @Override
    public Optional<StorageConfig> findById(Long id) {
        return localDefault.id().equals(id) ? Optional.of(localDefault) : Optional.empty();
    }

    /**
     * 返回查找缺省。
     *
     * @return 结果
     */
    @Override
    public Optional<StorageConfig> findDefault() {
        return Optional.of(localDefault);
    }

    /**
     * 返回列出是否启用。
     *
     * @return 结果
     */
    @Override
    public List<StorageConfig> listEnabled() {
        return List.of(localDefault);
    }

    /**
     * markChanged。
     */
    @Override
    public void markChanged() {
    }

    /**
     * 返回查找按Digest。
     *
     * @param tenantId 租户标识
     * @param sha256 sha256
     * @param size 大小
     * @return 结果
     */
    @Override
    public Optional<FileBlob> findByDigest(Long tenantId, String sha256, long size) {
        return blobBooks.findByDigest(tenantId, sha256, size);
    }

    /**
     * 返回查找内容块按标识。
     *
     * @param id 标识
     * @return 结果
     */
    @Override
    public Optional<FileBlob> findBlobById(Long id) {
        return blobBooks.findBlobById(id);
    }

    /**
     * 插入并返回保存后的记录。
     *
     * @param blob 内容块
     * @return 结果
     */
    @Override
    public FileBlob insert(FileBlob blob) {
        return blobBooks.insert(blob);
    }

    /**
     * adjust引用次数。
     *
     * @param id 标识
     * @param delta 增量
     */
    @Override
    public void adjustRefCount(Long id, int delta) {
        blobBooks.adjustRefCount(id, delta);
    }

    /**
     * 删除按标识。
     *
     * @param id 标识
     */
    @Override
    public void deleteById(Long id) {
        blobBooks.deleteById(id);
    }

    /**
     * 插入并返回保存后的记录。
     *
     * @param grant 授权
     * @return 结果
     */
    @Override
    public FileGrant insert(FileGrant grant) {
        long id = Objects.isNull(grant.id()) ? ids.getAndIncrement() : grant.id();
        FileGrant stored = new FileGrant(
                id, grant.tenantId(), grant.fileId(), grant.subjectType(), grant.subjectId(),
                grant.action(), grant.expiresAt());
        grants.add(stored);
        return stored;
    }

    /**
     * 返回是否有动作。
     *
     * @param tenantId 租户标识
     * @param fileId 文件标识
     * @param subjectType 主体类型
     * @param subjectId 主体标识
     * @param action 动作
     * @return 是否满足
     */
    @Override
    public boolean hasAction(Long tenantId, String fileId, String subjectType, String subjectId, String action) {
        LocalDateTime now = LocalDateTime.now();
        return grants.stream().anyMatch(row -> tenantId.equals(row.tenantId())
                && eq(fileId, row.fileId())
                && eq(subjectType, row.subjectType())
                && eq(subjectId, row.subjectId())
                && eq(action, row.action())
                && (Objects.isNull(row.expiresAt()) || row.expiresAt().isAfter(now)));
    }

    /**
     * 是否允许这次访问。
     *
     * @param tenantId 租户标识
     * @param fileId 文件标识
     * @param action 动作
     * @param context 上下文
     * @param now 当前时刻
     * @return 是否满足
     */
    @Override
    public boolean allows(Long tenantId, String fileId, String action, FileAccessContext context, LocalDateTime now) {
        if (Objects.isNull(context)) {
            return false;
        }
        if (Objects.nonNull(context.userId()) && hasAction(tenantId, fileId, FileGrant.SUBJECT_USER,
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

    /**
     * 插入并返回保存后的记录。
     *
     * @param metadata 元数据
     * @return 结果
     */
    @Override
    public FileMetadata insert(FileMetadata metadata) {
        long id = Objects.isNull(metadata.id()) ? ids.getAndIncrement() : metadata.id();
        LocalDateTime now = LocalDateTime.now();
        FileMetadata stored = new FileMetadata(
                id, metadata.tenantId(), metadata.fileId(), metadata.storageConfigId(), metadata.storageType(),
                metadata.bucket(), metadata.objectKey(), metadata.originalName(), metadata.extension(),
                metadata.contentType(), metadata.size(), metadata.checksum(),
                Objects.isNull(metadata.audience()) ? FileAudience.PRIVATE : metadata.audience(),
                metadata.role(), metadata.blobId(), metadata.audienceVersion(),
                metadata.ownerType(), metadata.ownerId(), metadata.businessType(), metadata.businessId(),
                metadata.uploaderId(), metadata.groupId(), metadata.expireAt(), metadata.downloadCount(),
                metadata.thumbnailObjectKey(), metadata.deleted(), metadata.deletedTime(),
                Objects.isNull(metadata.createTime()) ? now : metadata.createTime(),
                Objects.isNull(metadata.updateTime()) ? now : metadata.updateTime());
        files.put(key(stored.tenantId(), stored.fileId()), stored);
        return stored;
    }

    /**
     * 返回查找按文件标识。
     *
     * @param tenantId 租户标识
     * @param fileId 文件标识
     * @return 结果
     */
    @Override
    public Optional<FileMetadata> findByFileId(Long tenantId, String fileId) {
        return Optional.ofNullable(files.get(key(tenantId, fileId)));
    }

    /**
     * 返回查找按文件标识Global。
     *
     * @param fileId 文件标识
     * @return 结果
     */
    @Override
    public Optional<FileMetadata> findByFileIdGlobal(String fileId) {
        return files.values().stream().filter(row -> eq(fileId, row.fileId())).findFirst();
    }

    /**
     * 返回查找秒传Match。
     *
     * @param tenantId 租户标识
     * @param checksum 校验和
     * @param size 大小
     * @return 结果
     */
    @Override
    public Optional<FileMetadata> findInstantMatch(Long tenantId, String checksum, long size) {
        return files.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && !row.deleted()
                        && eq(checksum, row.checksum()) && row.size() == size)
                .findFirst();
    }

    /**
     * 更新受众。
     *
     * @param tenantId 租户标识
     * @param fileId 文件标识
     * @param audience 受众
     * @param audienceVersion 受众版本
     */
    @Override
    public void updateAudience(Long tenantId, String fileId, FileAudience audience, int audienceVersion) {
        files.computeIfPresent(key(tenantId, fileId),
                (k, row) -> copy(row, audience, audienceVersion, row.downloadCount(), row.deleted(), row.deletedTime()));
    }

    /**
     * mark已删除。
     *
     * @param tenantId 租户标识
     * @param fileId 文件标识
     */
    @Override
    public void markDeleted(Long tenantId, String fileId) {
        files.computeIfPresent(key(tenantId, fileId),
                (k, row) -> copy(row, row.audience(), row.audienceVersion(), row.downloadCount(), true, LocalDateTime.now()));
    }

    /**
     * increment下载次数。
     *
     * @param tenantId 租户标识
     * @param fileId 文件标识
     */
    @Override
    public void incrementDownloadCount(Long tenantId, String fileId) {
        files.computeIfPresent(key(tenantId, fileId),
                (k, row) -> copy(row, row.audience(), row.audienceVersion(), row.downloadCount() + 1,
                        row.deleted(), row.deletedTime()));
    }

    /**
     * 返回列出GraceExpired。
     *
     * @param before 之前
     * @param limit 上限
     * @return 结果
     */
    @Override
    public List<FileMetadata> listGraceExpired(LocalDateTime before, int limit) {
        return files.values().stream()
                .filter(row -> row.deleted() && Objects.nonNull(row.deletedTime()) && row.deletedTime().isBefore(before))
                .limit(limit)
                .toList();
    }

    /**
     * 返回次数活跃References。
     *
     * @param tenantId 租户标识
     * @param objectKey 对象键
     * @return 数值
     */
    @Override
    public long countActiveReferences(Long tenantId, String objectKey) {
        return files.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && !row.deleted() && eq(objectKey, row.objectKey()))
                .count();
    }

    /**
     * 删除Physical。
     *
     * @param tenantId 租户标识
     * @param fileId 文件标识
     */
    @Override
    public void deletePhysical(Long tenantId, String fileId) {
        files.remove(key(tenantId, fileId));
    }

    /**
     * 返回列出Expired。
     *
     * @param now 当前时刻
     * @param limit 上限
     * @return 结果
     */
    @Override
    public List<FileMetadata> listExpired(LocalDateTime now, int limit) {
        return files.values().stream()
                .filter(row -> !row.deleted() && Objects.nonNull(row.expireAt()) && !row.expireAt().isAfter(now))
                .limit(limit)
                .toList();
    }

    /**
     * 返回页面按归属。
     *
     * @param tenantId 租户标识
     * @param ownerType 归属类型
     * @param ownerId 归属标识
     * @param offset 偏移
     * @param limit 上限
     * @return 结果
     */
    @Override
    public List<FileMetadata> pageByOwner(Long tenantId, String ownerType, Long ownerId, int offset, int limit) {
        return files.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && !row.deleted()
                        && eq(ownerType, row.ownerType()) && ownerId.equals(row.ownerId()))
                .skip(Math.max(offset, 0))
                .limit(limit)
                .toList();
    }

    /**
     * increment。
     *
     * @param tenantId 租户标识
     * @param ownerType 归属类型
     * @param ownerId 归属标识
     * @param bytes 字节
     */
    @Override
    public void increment(Long tenantId, String ownerType, Long ownerId, long bytes) {
        usages.compute(usageKey(tenantId, ownerType, ownerId), (k, row) -> Objects.isNull(row)
                ? new FileUsage(tenantId, ownerType, ownerId, Math.max(bytes, 0), 1, LocalDateTime.now())
                : new FileUsage(tenantId, ownerType, ownerId, row.usedBytes() + bytes,
                row.fileCount() + 1, LocalDateTime.now()));
    }

    /**
     * decrement。
     *
     * @param tenantId 租户标识
     * @param ownerType 归属类型
     * @param ownerId 归属标识
     * @param bytes 字节
     */
    @Override
    public void decrement(Long tenantId, String ownerType, Long ownerId, long bytes) {
        usages.computeIfPresent(usageKey(tenantId, ownerType, ownerId), (k, row) -> new FileUsage(
                tenantId, ownerType, ownerId, Math.max(0, row.usedBytes() - bytes),
                Math.max(0, row.fileCount() - 1), LocalDateTime.now()));
    }

    /**
     * 返回查找。
     *
     * @param tenantId 租户标识
     * @param ownerType 归属类型
     * @param ownerId 归属标识
     * @return 结果
     */
    @Override
    public Optional<FileUsage> find(Long tenantId, String ownerType, Long ownerId) {
        return Optional.ofNullable(usages.get(usageKey(tenantId, ownerType, ownerId)));
    }

    /**
     * 返回列出按租户And类型。
     *
     * @param tenantId 租户标识
     * @param ownerType 归属类型
     * @return 结果
     */
    @Override
    public List<FileUsage> listByTenantAndType(Long tenantId, String ownerType) {
        return usages.values().stream()
                .filter(row -> tenantId.equals(row.tenantId()) && eq(ownerType, row.ownerType()))
                .toList();
    }

    /**
     * 返回租户配额。
     *
     * @param tenantId 租户标识
     * @return 结果
     */
    @Override
    public Optional<String> tenantQuota(Long tenantId) {
        return Optional.empty();
    }

    /**
     * append。
     *
     * @param log 日志
     */
    @Override
    public synchronized void append(FileDownloadLog log) {
        downloads.add(log);
    }

    /**
     * 返回清理Expired。
     *
     * @param before 之前
     * @param limit 上限
     * @return 数值
     */
    @Override
    public synchronized int cleanExpired(LocalDateTime before, int limit) {
        int removed = 0;
        var it = downloads.iterator();
        while (it.hasNext() && removed < limit) {
            FileDownloadLog row = it.next();
            if (Objects.nonNull(row.downloadTime()) && row.downloadTime().isBefore(before)) {
                it.remove();
                removed++;
            }
        }
        return removed;
    }

    /**
     * 插入并返回保存后的记录。
     *
     * @param session 会话
     * @return 结果
     */
    @Override
    public FileUploadSession insert(FileUploadSession session) {
        long id = Objects.isNull(session.id()) ? ids.getAndIncrement() : session.id();
        FileUploadSession stored = new FileUploadSession(
                id, session.uploadId(), session.tenantId(), session.storageConfigId(), session.bucket(),
                session.objectKey(), session.originalName(), session.contentType(), session.totalSize(),
                session.totalParts(), session.receivedParts(), session.status(), session.businessParamsJson(),
                session.lastActiveTime(), session.pausedTime(), session.expireAt(), session.createTime());
        sessions.put(stored.uploadId(), stored);
        return stored;
    }

    /**
     * 返回查找按上传标识。
     *
     * @param uploadId 上传标识
     * @return 结果
     */
    @Override
    public Optional<FileUploadSession> findByUploadId(String uploadId) {
        return Optional.ofNullable(sessions.get(uploadId));
    }

    /**
     * 记录分片。
     *
     * @param uploadId 上传标识
     * @param partNumber 分片序号
     */
    @Override
    public void recordPart(String uploadId, int partNumber) {
        sessions.computeIfPresent(uploadId, (k, row) -> copySession(row, row.receivedParts() + "," + partNumber,
                row.status(), LocalDateTime.now(), row.pausedTime()));
    }

    /**
     * mark暂停。
     *
     * @param uploadId 上传标识
     */
    @Override
    public void markPaused(String uploadId) {
        sessions.computeIfPresent(uploadId, (k, row) -> copySession(row, row.receivedParts(),
                FileUploadSession.STATUS_PAUSED, row.lastActiveTime(), LocalDateTime.now()));
    }

    /**
     * markResumed。
     *
     * @param uploadId 上传标识
     */
    @Override
    public void markResumed(String uploadId) {
        sessions.computeIfPresent(uploadId, (k, row) -> copySession(row, row.receivedParts(),
                FileUploadSession.STATUS_ACTIVE, LocalDateTime.now(), null));
    }

    /**
     * 删除按上传标识。
     *
     * @param uploadId 上传标识
     */
    @Override
    public void deleteByUploadId(String uploadId) {
        sessions.remove(uploadId);
    }

    /**
     * 返回列出Recyclable。
     *
     * @param activeDeadline 活跃截止
     * @param pausedDeadline 暂停截止
     * @param limit 上限
     * @return 结果
     */
    @Override
    public List<FileUploadSession> listRecyclable(LocalDateTime activeDeadline, LocalDateTime pausedDeadline, int limit) {
        return sessions.values().stream()
                .filter(row -> (FileUploadSession.STATUS_ACTIVE.equals(row.status())
                        && Objects.nonNull(row.lastActiveTime()) && row.lastActiveTime().isBefore(activeDeadline))
                        || (FileUploadSession.STATUS_PAUSED.equals(row.status())
                        && Objects.nonNull(row.pausedTime()) && row.pausedTime().isBefore(pausedDeadline)))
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
        return Objects.isNull(left) ? Objects.isNull(right) : left.equals(right);
    }

    /**
     * 内容块实现。与配置台账拆开，两边都可以叫 findById。
     *
     * @author lvpb
     * @since 2026-12-03
     */
    public final class BlobBooks {

        public Optional<FileBlob> findByDigest(Long tenantId, String sha256, long size) {
            return blobs.values().stream()
                    .filter(row -> tenantId.equals(row.tenantId())
                            && eq(sha256, row.sha256())
                            && row.size() == size)
                    .findFirst();
        }

        /**
         * 返回查找内容块按标识。
         *
         * @param id 标识
         * @return 结果
         */
        public Optional<FileBlob> findBlobById(Long id) {
            return Optional.ofNullable(blobs.get(id));
        }

        /**
         * 插入并返回保存后的记录。
         *
         * @param blob 内容块
         * @return 结果
         */
        public FileBlob insert(FileBlob blob) {
            long id = Objects.isNull(blob.id()) ? ids.getAndIncrement() : blob.id();
            FileBlob stored = new FileBlob(
                    id, blob.tenantId(), blob.sha256(), blob.size(), blob.storageConfigId(), blob.storageType(),
                    blob.bucket(), blob.objectKey(), blob.refCount(),
                    Objects.isNull(blob.createTime()) ? LocalDateTime.now() : blob.createTime());
            blobs.put(id, stored);
            return stored;
        }

        /**
         * adjust引用次数。
         *
         * @param id 标识
         * @param delta 增量
         */
        public void adjustRefCount(Long id, int delta) {
            blobs.computeIfPresent(id, (k, row) -> new FileBlob(
                    row.id(), row.tenantId(), row.sha256(), row.size(), row.storageConfigId(), row.storageType(),
                    row.bucket(), row.objectKey(), Math.max(0, row.refCount() + delta), row.createTime()));
        }

        /**
         * 删除按标识。
         *
         * @param id 标识
         */
        public void deleteById(Long id) {
            blobs.remove(id);
        }
    }

    /**
     * 返回列出按文件标识。
     *
     * @param tenantId 租户标识
     * @param fileId 文件标识
     * @return 结果
     */
    @Override
    public List<FileGrant> listByFileId(Long tenantId, String fileId) {
        LocalDateTime now = LocalDateTime.now();
        return grants.stream()
                .filter(row -> tenantId.equals(row.tenantId()) && eq(fileId, row.fileId())
                        && (Objects.isNull(row.expiresAt()) || row.expiresAt().isAfter(now)))
                .toList();
    }
}
