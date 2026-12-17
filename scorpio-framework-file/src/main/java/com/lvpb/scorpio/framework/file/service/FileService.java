package com.lvpb.scorpio.framework.file.service;

import java.util.UUID;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.spi.StorageSecretDecryptor;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.constant.FileConstants;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.security.FileDigests;
import com.lvpb.scorpio.framework.file.security.FileValidator;
import com.lvpb.scorpio.framework.file.spi.AttachedAccessCallback;
import com.lvpb.scorpio.framework.file.spi.CdnPurge;
import com.lvpb.scorpio.framework.file.spi.FileAccessContext;
import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.spi.FileRole;
import com.lvpb.scorpio.framework.file.spi.FileScanner;
import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.spi.ObjectStorageFactory;
import com.lvpb.scorpio.framework.file.spi.ReadPurpose;
import com.lvpb.scorpio.framework.file.store.FileBlob;
import com.lvpb.scorpio.framework.file.store.FileBlobStore;
import com.lvpb.scorpio.framework.file.store.FileDownloadLog;
import com.lvpb.scorpio.framework.file.store.FileDownloadLogStore;
import com.lvpb.scorpio.framework.file.store.FileGrantStore;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileMetadataStore;
import com.lvpb.scorpio.framework.file.store.FileUploadSession;
import com.lvpb.scorpio.framework.file.store.FileUsageStore;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import com.lvpb.scorpio.framework.file.store.StorageConfigStore;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * 文件服务（契约 24）。
 *
 * <p>path/object/transfer：{@link #put} / {@link #urlOf} / {@link #readByKey}，无台账、不读租户。
 * library/ops：现行 upload / openContent / 受众；须显式 profile。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class FileService {

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    /** path 档本地桶段为空，磁盘布局为 {@code basePath/objectKey} */
    private static final String PATH_BUCKET = "";

    private final @Nullable FileMetadataStore metadataStore;
    private final @Nullable StorageConfigStore configStore;
    private final @Nullable FileUsageStore usageStore;
    private final @Nullable FileDownloadLogStore downloadLogStore;
    private final @Nullable FileBlobStore blobStore;
    private final @Nullable FileGrantStore grantStore;
    private final FileValidator validator;
    private final FileQuotaService quotaService;
    private final ScorpioFileProperties properties;
    private final @Nullable StorageSecretDecryptor secretDecryptor;
    private final @Nullable FileScanner scanner;
    private final ObjectStorageFactory storageFactory;
    private final @Nullable FileTicketService ticketService;
    private final PresignTokenFactory presignTokenFactory;
    private List<AttachedAccessCallback> attachedCallbacks = List.of();
    private @Nullable CdnPurge cdnPurge;
    private final ConcurrentHashMap<Long, ObjectStorage> storageCache = new ConcurrentHashMap<>();
    private volatile @Nullable ObjectStorage pathLocalStorage;

    /**
     * @param metadataStore    元数据
     * @param configStore      存储配置
     * @param usageStore       占用（governance 关闭时可以不写）
     * @param downloadLogStore 审计
     * @param blobStore        内容块
     * @param grantStore       授权
     * @param validator        校验
     * @param quotaService     配额
     * @param properties       配置
     * @param secretDecryptor  密钥解密，可空
     * @param scanner          扫描，可空
     * @param storageFactory   存储工厂
     * @param ticketService    短票
     */
    public FileService(@Nullable FileMetadataStore metadataStore,
                       @Nullable StorageConfigStore configStore,
                       @Nullable FileUsageStore usageStore,
                       @Nullable FileDownloadLogStore downloadLogStore,
                       @Nullable FileBlobStore blobStore,
                       @Nullable FileGrantStore grantStore,
                       FileValidator validator,
                       FileQuotaService quotaService,
                       ScorpioFileProperties properties,
                       @Nullable StorageSecretDecryptor secretDecryptor,
                       @Nullable FileScanner scanner,
                       ObjectStorageFactory storageFactory,
                       @Nullable FileTicketService ticketService) {
        this.metadataStore = metadataStore;
        this.configStore = configStore;
        this.usageStore = usageStore;
        this.downloadLogStore = downloadLogStore;
        this.blobStore = blobStore;
        this.grantStore = grantStore;
        this.validator = validator;
        this.quotaService = quotaService;
        this.properties = properties;
        this.secretDecryptor = secretDecryptor;
        this.scanner = scanner;
        this.storageFactory = storageFactory;
        this.ticketService = ticketService;
        this.presignTokenFactory = PresignTokenFactory.of(properties);
    }

    /**
     * 打开结果（票内用途已签死）。
     *
     * @param metadata 元数据
     * @param purpose  票内用途
     * @param body     内容流
     * @author lvpb
     * @since 2026-12-02
     */
    public record OpenedFile(FileMetadata metadata, ReadPurpose purpose, InputStream body) {
    }

    /**
     * path 档写入：落盘并返回可重启访问的完整 URL。不读租户、不写台账。
     *
     * @param command 流与文件名；禁止带 audience/role/business*
     * @return 结果（业务表默认存 url）
     */
    public FilePutResult put(FileUploadCommand command) {
        requirePathApi();
        if (Objects.isNull(command)) {
            throw new FrameworkException(FileReason.FILE_NAME_INVALID);
        }
        if (Objects.nonNull(command.audience()) || Objects.nonNull(command.role())
                || (StringUtils.hasText(command.businessType())) || (StringUtils.hasText(command.businessId()))) {
            throw new FrameworkException(FileReason.FILE_PROFILE_UNSUPPORTED);
        }
        if ((!StringUtils.hasText(properties.resolvedDomain()))) {
            throw new FrameworkException(FileReason.FILE_DOMAIN_REQUIRED);
        }
        String basename = validator.validateName(command.originalName());
        FileDigests.DigestResult digest = digestAndScan(command, basename);
        String extension = validator.validateType(basename, declaredMime(command), digest.magicHeader());
        validator.validateSize(digest.size());
        String mime = declaredMime(command);
        String objectKey = generateObjectKey(extension);
        pathStorage().upload(PATH_BUCKET, objectKey, new ByteArrayInputStream(digest.content()), digest.size(), mime);
        return new FilePutResult(urlOf(objectKey), objectKey, StorageConfig.TYPE_LOCAL, digest.size(), mime, basename);
    }

    /**
     * 按当前 domain + public-path-prefix 重拼完整 URL。
     *
     * @param objectKey 相对键
     * @return 完整 URL
     */
    public String urlOf(String objectKey) {
        requirePathApi();
        assertSafeObjectKey(objectKey);
        if ((!StringUtils.hasText(properties.resolvedDomain()))) {
            throw new FrameworkException(FileReason.FILE_DOMAIN_REQUIRED);
        }
        return properties.resolvedDomain() + properties.resolvedPublicPathPrefix() + "/" + objectKey;
    }

    /**
     * 按 objectKey 读流（path 档）。
     *
     * @param objectKey 相对键
     * @return 内容流
     */
    public InputStream readByKey(String objectKey) {
        requirePathApi();
        assertSafeObjectKey(objectKey);
        return pathStorage().download(PATH_BUCKET, objectKey);
    }

    /**
     * 按 objectKey 删除（path 档）。
     *
     * @param objectKey 相对键
     */
    public void deleteByKey(String objectKey) {
        requirePathApi();
        assertSafeObjectKey(objectKey);
        pathStorage().delete(PATH_BUCKET, objectKey);
    }

    /**
     * 上传。同租户同摘要同大小复用 Blob，新 fileId；调用方看不到 instant 标志。
     *
     * @param command 命令
     * @return 新文件行
     */
    public FileMetadata upload(FileUploadCommand command) {
        requireLibraryApi();
        Long tenantId = requireTenant();
        requireStores();
        String basename = validator.validateName(command.originalName());
        StorageConfig config = resolveStorage(command.storageConfigId());
        FileDigests.DigestResult digest = digestAndScan(command, basename);
        String extension = validator.validateType(basename, declaredMime(command), digest.magicHeader());
        validator.validateSize(digest.size());
        quotaService.checkQuota(tenantId, digest.size());

        FileAudience audience = Objects.isNull(command.audience()) ? FileAudience.PRIVATE : command.audience();
        FileRole role = Objects.isNull(command.role()) ? FileRole.LIBRARY : command.role();
        Owner owner = resolveOwner(command);
        String mime = declaredMime(command);

        Optional<FileBlob> hit = blobStore.findByDigest(tenantId, digest.sha256(), digest.size());
        if (hit.isPresent()) {
            return attachExisting(tenantId, command, hit.get(), basename, extension, mime, digest, audience, role, owner);
        }
        String bucket = (!StringUtils.hasText(config.bucketName()) ? "scorpio-file" : config.bucketName());
        String objectKey = generateObjectKey(extension);
        ObjectStorage storage = storageOf(config);
        storage.upload(bucket, objectKey, new ByteArrayInputStream(digest.content()), digest.size(), mime);
        FileBlob blob = blobStore.insert(new FileBlob(
                null, tenantId, digest.sha256(), digest.size(), config.id(), config.storageType(),
                bucket, objectKey, 1, LocalDateTime.now()));
        try {
            FileMetadata metadata = metadataStore.insert(newMetadata(
                    tenantId, config, bucket, objectKey, basename, extension, mime, digest, audience, role,
                    blob.id(), owner, command));
            addUsage(tenantId, owner, digest.size());
            appendUploadLog(metadata);
            return metadata;
        } catch (RuntimeException ex) {
            blobStore.delete(blob.id());
            try {
                storage.delete(bucket, objectKey);
            } catch (RuntimeException suppressed) {
                log.error("[scorpio][file] 元数据失败后删对象也失败: {}/{} {}", bucket, objectKey, suppressed.getMessage());
            }
            throw ex;
        }
    }

    /**
     * 分片合并完成后登记：读已合并对象、摘要、配额、内容块去重，并写占用双行。
     *
     * @param session      已完成的会话（对象已在存储中）
     * @param audience     受众，空则 PRIVATE
     * @param role         角色，空则 LIBRARY
     * @param businessType 挂接，不参与鉴权
     * @param businessId   挂接，不参与鉴权
     * @return 新文件行
     */
    public FileMetadata registerCompletedObject(FileUploadSession session, @Nullable FileAudience audience,
                                                @Nullable FileRole role, @Nullable String businessType,
                                                @Nullable String businessId) {
        requireLibraryApi();
        Long tenantId = requireTenant();
        requireStores();
        if (Objects.isNull(session) || !tenantId.equals(session.tenantId())) {
            throw new FrameworkException(FileReason.FILE_TENANT_REQUIRED);
        }
        StorageConfig config = configStore.findById(session.storageConfigId())
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
        ObjectStorage storage = storageOf(config);
        byte[] content;
        try (InputStream in = storage.download(session.bucket(), session.objectKey())) {
            content = in.readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("读取已合并对象失败: " + ex.getMessage(), ex);
        }
        FileUploadCommand command = FileUploadCommand.builder()
                .stream(new ByteArrayInputStream(content))
                .originalName(session.originalName())
                .contentType(session.contentType())
                .size((long) content.length)
                .audience(audience)
                .role(role)
                .businessType(businessType)
                .businessId(businessId)
                .storageConfigId(session.storageConfigId())
                .build();
        String basename = validator.validateName(command.originalName());
        FileDigests.DigestResult digest = digestAndScan(command, basename);
        String extension = validator.validateType(basename, declaredMime(command), digest.magicHeader());
        validator.validateSize(digest.size());
        quotaService.checkQuota(tenantId, digest.size());
        FileAudience effectiveAudience = Objects.isNull(audience) ? FileAudience.PRIVATE : audience;
        FileRole effectiveRole = Objects.isNull(role) ? FileRole.LIBRARY : role;
        Owner owner = resolveOwner(command);
        String mime = declaredMime(command);
        Optional<FileBlob> hit = blobStore.findByDigest(tenantId, digest.sha256(), digest.size());
        if (hit.isPresent()) {
            FileBlob existing = hit.get();
            if (!existing.objectKey().equals(session.objectKey())) {
                try {
                    storage.delete(session.bucket(), session.objectKey());
                } catch (RuntimeException ex) {
                    log.error("[scorpio][file] 分片去重后删新对象失败: {}", ex.getMessage());
                }
            }
            return attachExisting(tenantId, command, existing, basename, extension, mime, digest,
                    effectiveAudience, effectiveRole, owner);
        }
        FileBlob blob = blobStore.insert(new FileBlob(
                null, tenantId, digest.sha256(), digest.size(), config.id(), config.storageType(),
                session.bucket(), session.objectKey(), 1, LocalDateTime.now()));
        try {
            FileMetadata metadata = metadataStore.insert(newMetadata(
                    tenantId, config, session.bucket(), session.objectKey(), basename, extension, mime, digest,
                    effectiveAudience, effectiveRole, blob.id(), owner, command));
            addUsage(tenantId, owner, digest.size());
            appendUploadLog(metadata);
            return metadata;
        } catch (RuntimeException ex) {
            blobStore.delete(blob.id());
            throw ex;
        }
    }

    /**
     * 按当前受众读内容。
     *
     * @param fileId  文件 ID
     * @param purpose 用途
     * @return 流
     */
    public InputStream readContent(String fileId, ReadPurpose purpose) {
        requireLibraryApi();
        return readContentInTenant(requireTenant(), fileId, purpose);
    }

    /**
     * 显式租户读（管理端预览）。上下文没有租户时用参数租户做 TENANT 比对。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     * @param purpose  用途
     * @return 流
     */
    public InputStream readContentInTenant(Long tenantId, String fileId, ReadPurpose purpose) {
        requireLibraryApi();
        if (Objects.isNull(tenantId)) {
            throw new FrameworkException(FileReason.FILE_TENANT_REQUIRED);
        }
        FileMetadata metadata = requireFile(tenantId, fileId);
        FileAccessContext context = currentContext();
        if (Objects.isNull(context.tenantId()) || !tenantId.equals(context.tenantId())) {
            throw new FrameworkException(FileReason.FILE_TENANT_REQUIRED);
        }
        assertCanRead(metadata, context);
        return openStream(metadata, purpose);
    }

    /**
     * 验票后按票内用途给流，并再查 audienceVersion。
     *
     * @param token 短票
     * @return 打开结果
     */
    public OpenedFile openByTicket(String token) {
        requireLibraryApi();
        FileTicketService.FileTicket ticket = ticketService.verify(token)
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_PRESIGN_INVALID));
        FileMetadata metadata = metadataStore.findByFileId(ticket.tenantId(), ticket.fileId())
                .filter(row -> !row.deleted())
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_NOT_FOUND));
        if (metadata.audienceVersion() != ticket.audienceVersion()) {
            throw new FrameworkException(FileReason.FILE_PRESIGN_INVALID);
        }
        return new OpenedFile(metadata, ticket.purpose(), openStream(metadata, ticket.purpose()));
    }

    /**
     * 公开读。非 PUBLIC 表现为不存在。
     *
     * @param fileId 文件 ID
     * @return 流
     */
    public InputStream openPublic(String fileId) {
        return openPublicFile(fileId).body();
    }

    /**
     * 公开读（带元数据，供平台 HTTP 层写 Content-Type）。
     *
     * @param fileId 文件 ID
     * @return 打开结果
     */
    public OpenedFile openPublicFile(String fileId) {
        requireLibraryApi();
        FileMetadata metadata = metadataStore.findByFileIdGlobal(fileId)
                .filter(row -> !row.deleted()
                        && row.role() == FileRole.LIBRARY
                        && row.audience() == FileAudience.PUBLIC)
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_NOT_FOUND));
        return new OpenedFile(metadata, ReadPurpose.BROWSE, openStream(metadata, ReadPurpose.BROWSE));
    }

    /**
     * PUBLIC 稳定 URL；否则 null。
     *
     * @param metadata 元数据
     * @return URL
     */
    public @Nullable String publicUrl(FileMetadata metadata) {
        requireLibraryApi();
        return ticketService.publicUrl(metadata);
    }

    /**
     * 稳定鉴权打开。附着文件额外走父数据回调。
     *
     * @param fileId  文件 ID
     * @param purpose 用途，空则 BROWSE
     * @return 元数据与流
     */
    public OpenedFile openContent(String fileId, ReadPurpose purpose) {
        requireLibraryApi();
        Long tenantId = requireTenant();
        FileMetadata metadata = requireFile(tenantId, fileId);
        assertCanRead(metadata, currentContext());
        ReadPurpose effective = Objects.isNull(purpose) ? ReadPurpose.BROWSE : purpose;
        return new OpenedFile(metadata, effective, openStream(metadata, effective));
    }

    /**
     * 列表附带的稳定地址（非过期票）。
     *
     * @param metadata 元数据
     * @return URL
     */
    public String stableContentUrl(FileMetadata metadata) {
        requireLibraryApi();
        if (metadata.role() == FileRole.LIBRARY && metadata.audience() == FileAudience.PUBLIC) {
            return properties.resolvedPublicPrefix() + "/" + metadata.fileId() + "/content";
        }
        return "/file/" + metadata.fileId() + "/content";
    }

    /**
     * 按当前租户解析稳定地址。
     *
     * @param fileId 文件 ID
     * @return URL
     */
    public String stableContentUrl(String fileId) {
        return stableContentUrl(requireFile(requireTenant(), fileId));
    }

    /**
     * 装配附着回调与 CDN 失效。
     *
     * @param callbacks 父数据回调
     * @param purge     CDN，可空
     */
    public void bindExtensions(List<AttachedAccessCallback> callbacks, @Nullable CdnPurge purge) {
        this.attachedCallbacks = Objects.isNull(callbacks) ? List.of() : List.copyOf(callbacks);
        this.cdnPurge = purge;
    }

    /**
     * 库文件浏览票（验受众；附着文件不签）。
     *
     * @param fileIds 文件 ID
     * @return fileId → URL
     */
    public Map<String, String> issueLibraryTickets(Collection<String> fileIds) {
        requireLibraryApi();
        return ticketService.issueBrowseTickets(fileIds);
    }

    /**
     * @param fileIds   文件 ID
     * @param urlPrefix 短票前缀
     * @return fileId → URL
     */
    public Map<String, String> issueLibraryTickets(Collection<String> fileIds, String urlPrefix) {
        requireLibraryApi();
        return ticketService.issueBrowseTickets(fileIds, urlPrefix);
    }

    /**
     * 委托签发。调用方声明父数据已授权。
     *
     * @param fileIds 文件 ID
     * @param purpose 用途
     * @return fileId → URL
     */
    public Map<String, String> issueDelegatedTickets(Collection<String> fileIds, ReadPurpose purpose) {
        requireLibraryApi();
        return ticketService.issueDelegatedTickets(fileIds, purpose);
    }

    /**
     * @param fileIds   文件 ID
     * @param purpose   用途
     * @param urlPrefix 短票前缀
     * @return fileId → URL
     */
    public Map<String, String> issueDelegatedTickets(Collection<String> fileIds, ReadPurpose purpose, String urlPrefix) {
        requireLibraryApi();
        return ticketService.issueDelegatedTickets(fileIds, purpose, urlPrefix);
    }

    /**
     * 改受众并抬高版本，已发出的短票和公开前缀立即失效。
     *
     * @param fileId   文件 ID
     * @param audience 新受众
     */
    public void changeAudience(String fileId, FileAudience audience) {
        requireLibraryApi();
        Long tenantId = requireTenant();
        FileMetadata metadata = requireFile(tenantId, fileId);
        assertCanWrite(metadata, currentContext());
        String previousPublic = metadata.audience() == FileAudience.PUBLIC ? stableContentUrl(metadata) : null;
        metadataStore.updateAudience(tenantId, fileId, audience, metadata.audienceVersion() + 1);
        if (Objects.nonNull(previousPublic) && audience != FileAudience.PUBLIC && Objects.nonNull(cdnPurge)) {
            cdnPurge.purge(previousPublic);
        }
    }

    /**
     * 预签名（S3 原生；local 回落旧 HMAC）。敏感场景优先用短票。
     *
     * @param fileId 文件 ID
     * @param ttl    有效期
     * @return URL 或令牌
     */
    public String presign(String fileId, Duration ttl) {
        requireLibraryApi();
        Long tenantId = requireTenant();
        FileMetadata metadata = requireFile(tenantId, fileId);
        assertCanRead(metadata, currentContext());
        Duration effective = Objects.isNull(ttl) ? properties.getPresignedUrlTtl() : ttl;
        if (Objects.isNull(effective) || effective.compareTo(Duration.ofHours(1)) > 0) {
            effective = Duration.ofHours(1);
        }
        ObjectStorage storage = storageOf(metadata);
        appendAudit(metadata, FileDownloadLog.SOURCE_PRESIGNED, ReadPurpose.DOWNLOAD.name());
        if (storage.supportsPresign()) {
            return storage.presign(metadata.bucket(), metadata.objectKey(), effective);
        }
        return ticketService.issueRaw(metadata, ReadPurpose.DOWNLOAD);
    }

    /**
     * 逻辑删：立刻扣 owner 与 TENANT/0 两行占用，并减少 Blob 引用。
     *
     * @param fileId 文件 ID
     */
    public void delete(String fileId) {
        requireLibraryApi();
        Long tenantId = requireTenant();
        FileMetadata metadata = requireFile(tenantId, fileId);
        assertCanWrite(metadata, currentContext());
        metadataStore.markDeleted(tenantId, fileId);
        if (Objects.nonNull(metadata.blobId()) && Objects.nonNull(blobStore)) {
            blobStore.decrementRef(metadata.blobId());
        }
        subtractUsage(tenantId, metadata.ownerType(), metadata.ownerId(), metadata.size());
    }

    /**
     * 按配置取存储客户端（分片服务复用缓存）。
     *
     * @param config 配置
     * @return 存储
     */
    public ObjectStorage storageOfById(StorageConfig config) {
        return storageOf(config);
    }

    /**
     * 清空存储客户端缓存。
     */
    public void invalidateStorageCache() {
        storageCache.clear();
    }

    private FileMetadata attachExisting(Long tenantId, FileUploadCommand command, FileBlob blob,
                                        String basename, String extension, String mime,
                                        FileDigests.DigestResult digest, FileAudience audience, FileRole role,
                                        Owner owner) {
        blobStore.incrementRef(blob.id());
        try {
            StorageConfig config = configStore.findById(blob.storageConfigId()).orElseThrow(
                    () -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
            FileMetadata metadata = metadataStore.insert(newMetadata(
                    tenantId, config, blob.bucket(), blob.objectKey(), basename, extension, mime, digest,
                    audience, role, blob.id(), owner, command));
            addUsage(tenantId, owner, digest.size());
            appendUploadLog(metadata);
            return metadata;
        } catch (RuntimeException ex) {
            blobStore.decrementRef(blob.id());
            throw ex;
        }
    }

    private FileMetadata newMetadata(Long tenantId, StorageConfig config, String bucket, String objectKey,
                                     String basename, String extension, String mime, FileDigests.DigestResult digest,
                                     FileAudience audience, FileRole role, Long blobId, Owner owner,
                                     FileUploadCommand command) {
        LocalDateTime now = LocalDateTime.now();
        return new FileMetadata(
                null, tenantId, UUID.randomUUID().toString().replace("-", ""), config.id(), config.storageType(), bucket, objectKey,
                basename, extension, mime, digest.size(), digest.sha256(), audience, role, blobId, 1,
                owner.type(), owner.id(), command.businessType(), command.businessId(), currentUserId(),
                command.groupId(), null, 0, null, false, null, now, now);
    }

    private InputStream openStream(FileMetadata metadata, ReadPurpose purpose) {
        ReadPurpose effective = Objects.isNull(purpose) ? ReadPurpose.DOWNLOAD : purpose;
        if (effective == ReadPurpose.DOWNLOAD) {
            metadataStore.incrementDownloadCount(metadata.tenantId(), metadata.fileId());
        }
        appendAuditIfRequired(metadata, effective);
        return storageOf(metadata).download(metadata.bucket(), metadata.objectKey());
    }

    private FileDigests.DigestResult digestAndScan(FileUploadCommand command, String basename) {
        try {
            FileDigests.DigestResult digest = FileDigests.digest(command.stream());
            if (Objects.nonNull(scanner)) {
                FileScanner.ScanResult scan = scanner.scan(new ByteArrayInputStream(digest.content()), basename);
                if (scan == FileScanner.ScanResult.INFECTED) {
                    throw new FrameworkException(FileReason.FILE_INFECTED);
                }
            }
            return digest;
        } catch (FrameworkException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("文件读取失败: " + ex.getMessage(), ex);
        }
    }

    private void addUsage(Long tenantId, Owner owner, long bytes) {
        if (!properties.isGovernance() || Objects.isNull(usageStore)) {
            return;
        }
        usageStore.increment(tenantId, owner.type(), owner.id(), bytes);
        if (!(FileMetadata.OWNER_TENANT.equals(owner.type()) && Objects.equals(owner.id(), FileConstants.TENANT_OWNER_ID))) {
            usageStore.increment(tenantId, FileMetadata.OWNER_TENANT, FileConstants.TENANT_OWNER_ID, bytes);
        }
    }

    private void subtractUsage(Long tenantId, String ownerType, Long ownerId, long bytes) {
        if (!properties.isGovernance() || Objects.isNull(usageStore)) {
            return;
        }
        usageStore.decrement(tenantId, ownerType, ownerId, bytes);
        if (!(FileMetadata.OWNER_TENANT.equals(ownerType) && Objects.equals(ownerId, FileConstants.TENANT_OWNER_ID))) {
            usageStore.decrement(tenantId, FileMetadata.OWNER_TENANT, FileConstants.TENANT_OWNER_ID, bytes);
        }
    }

    private void appendAuditIfRequired(FileMetadata metadata, ReadPurpose purpose) {
        if (purpose == ReadPurpose.BROWSE) {
            return;
        }
        if (purpose == ReadPurpose.PREVIEW && !properties.getAudit().isPreviewAuditEnabled()) {
            return;
        }
        String extension = (Objects.isNull(metadata.extension()) ? "" : metadata.extension());
        if (properties.getAudit().getAuditExemptTypes().contains(extension)) {
            return;
        }
        String source = purpose == ReadPurpose.DOWNLOAD ? FileDownloadLog.SOURCE_FILE : FileDownloadLog.SOURCE_PREVIEW;
        appendAudit(metadata, source, purpose.name());
    }

    private void appendUploadLog(FileMetadata metadata) {
        if (!properties.getAudit().isEnabled() || properties.getAudit().getAuditExemptTypes()
                .contains((Objects.isNull(metadata.extension()) ? "" : metadata.extension()))) {
            return;
        }
        appendAudit(metadata, FileDownloadLog.SOURCE_FILE, "UPLOAD");
    }

    private void appendAudit(FileMetadata metadata, String source, String purpose) {
        if (Objects.isNull(downloadLogStore) || !properties.getAudit().isEnabled()) {
            return;
        }
        try {
            downloadLogStore.append(new FileDownloadLog(
                    null, metadata.tenantId(), UserContext.getUserId(), UserContext.getUsername(),
                    metadata.fileId(), metadata.originalName(), metadata.size(), source, purpose,
                    null, null, null, null, TraceContext.getTraceId(), LocalDateTime.now()));
        } catch (RuntimeException ex) {
            log.warn("[scorpio][file] 审计记录失败（不阻断）: {}", ex.getMessage());
        }
    }

    private StorageConfig resolveStorage(@Nullable Long configId) {
        if (Objects.isNull(configStore)) {
            throw new FrameworkException(FileReason.FILE_STORE_REQUIRED);
        }
        if (Objects.nonNull(configId)) {
            return configStore.findById(configId).filter(StorageConfig::enabled)
                    .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
        }
        return configStore.findDefault().filter(StorageConfig::enabled)
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
    }

    private ObjectStorage storageOf(StorageConfig config) {
        return storageCache.computeIfAbsent(config.id(), id -> createStorage(config));
    }

    private ObjectStorage storageOf(FileMetadata metadata) {
        return configStore.findById(metadata.storageConfigId())
                .map(this::storageOf)
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
    }

    private ObjectStorage createStorage(StorageConfig config) {
        return storageFactory.create(decryptSecret(config));
    }

    private void assertCanRead(FileMetadata metadata, FileAccessContext context) {
        if (metadata.role() == FileRole.ATTACHED) {
            assertAttached(metadata, context, true);
            return;
        }
        FileAccessGuard.assertReadable(metadata, context, grantStore);
    }

    private void assertCanWrite(FileMetadata metadata, FileAccessContext context) {
        if (metadata.role() == FileRole.ATTACHED) {
            assertAttached(metadata, context, false);
            return;
        }
        FileAccessGuard.assertWritable(metadata, context, grantStore);
    }

    private void assertAttached(FileMetadata metadata, FileAccessContext context, boolean read) {
        if (FileAccessGuard.isAdmin(context)) {
            return;
        }
        if (Objects.isNull(context.userId()) || !Objects.equals(context.tenantId(), metadata.tenantId())) {
            throw new FrameworkException(FileReason.FILE_ACCESS_DENIED);
        }
        for (AttachedAccessCallback callback : attachedCallbacks) {
            if (!callback.supports(metadata)) {
                continue;
            }
            boolean allowed = read ? callback.canRead(context, metadata) : callback.canWrite(context, metadata);
            if (allowed) {
                return;
            }
        }
        throw new FrameworkException(FileReason.FILE_ACCESS_DENIED);
    }

    private StorageConfig decryptSecret(StorageConfig config) {
        String cipher = config.secretKeyCipher();
        if (!StringUtils.hasText(cipher) || !cipher.startsWith("FPC1:")) {
            return config;
        }
        if (Objects.isNull(secretDecryptor)) {
            throw new FrameworkException(FileReason.FILE_SECRET_DECRYPT_FAILED,
                    "存储密钥为 FPC1 密文，但未装配 crypto");
        }
        String plain = secretDecryptor.decrypt(cipher);
        if (!StringUtils.hasText(Objects.requireNonNull(plain)) || plain.startsWith("FPC1:")) {
            throw new FrameworkException(FileReason.FILE_SECRET_DECRYPT_FAILED, "存储密钥解密失败");
        }
        return new StorageConfig(config.id(), config.tenantId(), config.configName(), config.storageType(),
                config.isDefault(), config.enabled(), config.endpoint(), config.accessKey(), plain,
                config.bucketName(), config.region(), config.basePath(), config.domain(), config.useHttps(),
                config.maxFileSize(), config.allowedTypes(), config.orderNum());
    }

    private Owner resolveOwner(FileUploadCommand command) {
        if ((StringUtils.hasText(command.ownerType())) && Objects.nonNull(command.ownerId())) {
            return new Owner(command.ownerType(), command.ownerId());
        }
        return new Owner(FileMetadata.OWNER_USER, Objects.requireNonNullElse(currentUserId(), 0L));
    }

    private String generateObjectKey(String extension) {
        String month = LocalDateTime.now().format(MONTH);
        return month + "/" + UUID.randomUUID().toString().replace("-", "") + ((!StringUtils.hasText(extension)) ? "" : "." + extension);
    }

    private FileMetadata requireFile(Long tenantId, String fileId) {
        if (Objects.isNull(metadataStore)) {
            throw new FrameworkException(FileReason.FILE_STORE_REQUIRED);
        }
        return metadataStore.findByFileId(tenantId, fileId)
                .filter(row -> !row.deleted())
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_NOT_FOUND));
    }

    private void requireStores() {
        if (Objects.isNull(metadataStore) || Objects.isNull(configStore) || Objects.isNull(blobStore)) {
            throw new FrameworkException(FileReason.FILE_STORE_REQUIRED);
        }
    }

    private void requirePathApi() {
        if (properties.isLibraryLike()) {
            throw new FrameworkException(FileReason.FILE_PROFILE_UNSUPPORTED);
        }
        if (properties.normalizedProfile().isEmpty() && Objects.nonNull(metadataStore)) {
            throw new FrameworkException(FileReason.FILE_PROFILE_UNSUPPORTED);
        }
    }

    private void requireLibraryApi() {
        if (properties.isPathLike()) {
            throw new FrameworkException(FileReason.FILE_PROFILE_UNSUPPORTED);
        }
        if (properties.normalizedProfile().isEmpty() && Objects.isNull(metadataStore)) {
            throw new FrameworkException(FileReason.FILE_PROFILE_UNSUPPORTED);
        }
    }

    private ObjectStorage pathStorage() {
        ObjectStorage existing = pathLocalStorage;
        if (Objects.nonNull(existing)) {
            return existing;
        }
        synchronized (this) {
            if (Objects.isNull(pathLocalStorage)) {
                StorageConfig config = new StorageConfig(
                        1L, 0L, "path-local", StorageConfig.TYPE_LOCAL, true, true,
                        null, null, null, "local", null, properties.resolvedBasePath(),
                        null, false, null, null, 0);
                pathLocalStorage = storageFactory.create(config);
            }
            return pathLocalStorage;
        }
    }

    private static void assertSafeObjectKey(String objectKey) {
        if ((!StringUtils.hasText(objectKey)) || objectKey.contains("..") || objectKey.startsWith("/")
                || objectKey.contains("\\")) {
            throw new FrameworkException(FileReason.FILE_NAME_INVALID);
        }
    }

    private Long requireTenant() {
        if (!properties.isRequireTenant()) {
            Long tenantId = TenantContext.getTenantId();
            return Objects.isNull(tenantId) ? 0L : tenantId;
        }
        Long tenantId = TenantContext.getTenantId();
        if (Objects.isNull(tenantId)) {
            throw new FrameworkException(FileReason.FILE_TENANT_REQUIRED);
        }
        return tenantId;
    }

    private @Nullable Long currentUserId() {
        return UserContext.getUserId();
    }

    /**
     * 当前请求上下文。角色标识、角色 ID、组织 ID 供 ROLE / DEPT Grant 核对。
     */
    private FileAccessContext currentContext() {
        Set<String> permissions = copyStrings(UserContext.getPermissions());
        Set<String> roleKeys = copyStrings(UserContext.getRoleKeys());
        Set<String> roleIds = copyLongIds(UserContext.getRoleIds());
        Set<Long> orgIds = copyLongs(UserContext.getOrgIds());
        boolean admin = permissions.contains("file:admin")
                || permissions.contains("*")
                || permissions.contains(UserInfo.PERMISSION_ALL)
                || roleKeys.contains(UserInfo.ROLE_SUPER_ADMIN)
                || roleKeys.contains("admin");
        return new FileAccessContext(
                TenantContext.getTenantId(), UserContext.getUserId(), admin, null,
                roleKeys, roleIds, orgIds, permissions);
    }

    private static Set<String> copyStrings(Set<String> values) {
        if (Objects.isNull(values) || values.isEmpty()) {
            return Set.of();
        }
        return values.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
    }

    private static Set<Long> copyLongs(Set<Long> values) {
        if (Objects.isNull(values) || values.isEmpty()) {
            return Set.of();
        }
        return values.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
    }

    private static Set<String> copyLongIds(Set<Long> values) {
        if (Objects.isNull(values) || values.isEmpty()) {
            return Set.of();
        }
        return values.stream().filter(Objects::nonNull).map(String::valueOf).collect(Collectors.toUnmodifiableSet());
    }

    private static String declaredMime(FileUploadCommand command) {
        return (!StringUtils.hasText(command.contentType()) ? "application/octet-stream" : command.contentType());
    }

    private record Owner(String type, Long id) {
    }
}
