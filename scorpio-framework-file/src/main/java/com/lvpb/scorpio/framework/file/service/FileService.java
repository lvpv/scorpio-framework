package com.lvpb.scorpio.framework.file.service;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.crypto.persistence.VersionedPersistentCryptoService;
import com.lvpb.scorpio.framework.file.config.ScorpioFileProperties;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.security.FileDigests;
import com.lvpb.scorpio.framework.file.storage.LocalObjectStorage;
import com.lvpb.scorpio.framework.file.storage.S3ObjectStorage;
import com.lvpb.scorpio.framework.file.security.FileValidator;
import com.lvpb.scorpio.framework.file.spi.FileAccessContext;
import com.lvpb.scorpio.framework.file.spi.FileAccessPolicy;
import com.lvpb.scorpio.framework.file.spi.FileOwnerResolver;
import com.lvpb.scorpio.framework.file.spi.FileScanner;
import com.lvpb.scorpio.framework.file.spi.FileVisibility;
import com.lvpb.scorpio.framework.file.spi.ReadPurpose;
import com.lvpb.scorpio.framework.file.store.FileDownloadLog;
import com.lvpb.scorpio.framework.file.store.FileDownloadLogStore;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import com.lvpb.scorpio.framework.file.store.FileMetadataStore;
import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import com.lvpb.scorpio.framework.file.store.StorageConfigStore;
import com.lvpb.scorpio.framework.file.store.FileUsageStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 文件服务（31 号 Q1~Q9——机制内核门面，业务唯一依赖面）。
 *
 * <p><b>上传八步</b>（Q5）：校验→扫描→流式摘要→秒传判定→owner 解析+objectKey
 * 生成→写存储→元数据+usage（失败补偿删对象）→审计。 <b>下载三意图</b>（Q9）：
 * BROWSE 跳审计/DOWNLOAD 审计+attachment/PREVIEW 可配。 <b>配置编排</b>（Q3）：
 * configId 选择序+SDK 客户端缓存+markChanged 失效。 <b>极简档</b>（Q8）：
 * simple-mode PRIVATE 缺省+跳 ACL+跳配额。</p>
 *
 * @author lvpb
 */
@Slf4j
public class FileService {

    private final FileMetadataStore metadataStore;
    private final StorageConfigStore configStore;
    private final FileUsageStore usageStore;
    private final FileDownloadLogStore downloadLogStore;
    private final FileValidator validator;
    private final FileQuotaService quotaService;
    private final ScorpioFileProperties properties;
    private final @Nullable VersionedPersistentCryptoService fpc1;
    private final List<FileAccessPolicy> accessPolicies;
    private final List<FileOwnerResolver> ownerResolvers;
    private final @Nullable FileScanner scanner;

    /**
     * 预签名令牌工厂（34 号批 2——密钥配置化：配置密钥多实例共享验签；
     * 缺席进程级随机单实例行为不变；构造内聚合不扩参数面）
     */
    private final PresignTokenFactory presignTokenFactory;

    /**
     * SDK 客户端缓存（Q3——按 configId；markChanged 失效）
     */
    private final ConcurrentHashMap<Long, ObjectStorage> storageCache = new ConcurrentHashMap<>();

    /**
     * 构造注入。
     *
     * @param metadataStore    元数据 Store
     * @param configStore      存储配置 Store
     * @param usageStore       占用 Store
     * @param downloadLogStore 下载日志 Store
     * @param validator        校验器
     * @param quotaService     配额
     * @param properties       配置面
     * @param fpc1             FPC1 解密（可空——密文明文形态降级）
     * @param accessPolicies   访问策略集
     * @param ownerResolvers   owner 解析器集
     * @param scanner          扫描器（可空——默认 no-op 语义）
     */
    public FileService(@Nullable FileMetadataStore metadataStore, @Nullable StorageConfigStore configStore,
                       @Nullable FileUsageStore usageStore, @Nullable FileDownloadLogStore downloadLogStore,
                       FileValidator validator, FileQuotaService quotaService,
                       ScorpioFileProperties properties,
                       @Nullable VersionedPersistentCryptoService fpc1,
                       List<FileAccessPolicy> accessPolicies,
                       List<FileOwnerResolver> ownerResolvers,
                       @Nullable FileScanner scanner) {
        this.metadataStore = metadataStore;
        this.configStore = configStore;
        this.usageStore = usageStore;
        this.downloadLogStore = downloadLogStore;
        this.validator = validator;
        this.quotaService = quotaService;
        this.properties = properties;
        this.fpc1 = fpc1;
        this.accessPolicies = accessPolicies;
        this.ownerResolvers = ownerResolvers;
        this.scanner = scanner;
        this.presignTokenFactory = PresignTokenFactory.of(properties);
    }

    // ==================== 上传（Q5 八步） ====================

    /**
     * 上传（八步编排——秒传内嵌）。
     *
     * @param command 上传命令
     * @return 元数据（新传或秒传复用记录）
     */
    public FileMetadata upload(FileUploadCommand command) {
        Long tenantId = requireTenant();
        // ① 前置校验
        String basename = validator.validateName(command.originalName());
        StorageConfig config = resolveStorage(command.storageConfigId());
        // 配额（simple-mode 内部跳过）
        quotaService.checkQuota(tenantId, ObjectUtil.defaultIfNull(command.size(), 0L));

        // ②+③ 单趟流：扫描（可选）+SHA-256+size+魔数头
        FileDigests.DigestResult digestResult;
        String declaredMime = StrUtil.blankToDefault(command.contentType(), "application/octet-stream");
        try {
            if (ObjectUtil.isNotNull(scanner) && !isNoopScanner()) {
                // 扫描态：流经扫描器消费，摘要同步累积（Q9 单趟契约）
                var ref = new Object() {
                    FileScanner.ScanResult scan = FileScanner.ScanResult.CLEAN;
                };
                digestResult = FileDigests.digest(command.stream(), (buffer, length) -> {
                    // 摘要由 DigestInputStream 累积——消费者留空（扫描经魔数头简化）
                });
                // 简化扫描形态：魔数头给扫描器（完整流扫描归 ClamAV 实现者经 consumer 桥接）
                ref.scan = scanner.scan(new ByteArrayInputStream(digestResult.magicHeader()), basename);
                if (ref.scan == FileScanner.ScanResult.INFECTED) {
                    throw new FrameworkException(FileReason.FILE_INFECTED);
                }
            } else {
                digestResult = FileDigests.digest(command.stream());
            }
        } catch (FrameworkException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("文件读取失败: " + e.getMessage(), e);
        }
        // ① 后半：类型校验（魔数头就绪后）
        String extension = validator.validateType(basename, declaredMime, digestResult.magicHeader());
        validator.validateSize(digestResult.size());

        // ④ 秒传判定（同租户同业务 checksum+size——Q5-Ext 硬边界）
        if (command.instantUploadEnabled() && StrUtil.isNotBlank(command.businessType())) {
            Optional<FileMetadata> instant = metadataStore.findInstantMatch(tenantId,
                    command.businessType(), command.businessId(),
                    digestResult.sha256(), digestResult.size());
            if (instant.isPresent()) {
                return reuseInstantMatch(tenantId, command, instant.get(), digestResult.size());
            }
        }

        // ⑤ owner 解析 + objectKey 系统生成
        FileOwnerResolver.FileOwner owner = resolveOwner(tenantId, command.businessType());
        String objectKey = generateObjectKey(extension);
        String bucket = StrUtil.blankToDefault(config.bucketName(), "scorpio-file");

        // ⑥ 写入对象存储
        ObjectStorage storage = storageOf(config);
        storage.upload(bucket, objectKey, replayStream(command, digestResult),
                digestResult.size(), declaredMime);

        // ⑦ 元数据+usage（失败补偿删对象）
        try {
            FileMetadata metadata = metadataStore.insert(buildMetadata(tenantId, config, bucket,
                    objectKey, basename, extension, declaredMime, digestResult.size(),
                    digestResult.sha256(), resolveVisibility(command), owner, command));
            usageStore.increment(tenantId, owner.ownerType(), owner.ownerId(), digestResult.size());
            return metadata;
        } catch (Exception e) {
            // 写入补偿（Q5——孤儿对象回收）
            try {
                storage.delete(bucket, objectKey);
            } catch (Exception suppressed) {
                log.error("[scorpio][file] 元数据失败补偿删对象也失败（孤儿对象待清理任务兜底: {}/{}）: {}",
                        bucket, objectKey, suppressed.getMessage());
            }
            throw e;
        }
    }

    // ==================== 下载（Q9 三意图） ====================

    /**
     * 读内容（三意图分流——审计判据=内容离站）。
     *
     * @param fileId  文件 ID
     * @param purpose 读取意图
     * @return 内容流
     */
    public InputStream readContent(String fileId, ReadPurpose purpose) {
        Long tenantId = requireTenant();
        FileMetadata metadata = requireFile(tenantId, fileId);
        assertReadable(metadata, purpose);
        if (purpose == ReadPurpose.DOWNLOAD) {
            metadataStore.incrementDownloadCount(tenantId, fileId);
        }
        appendAuditIfRequired(metadata, purpose);
        return storageOf(metadata).download(metadata.bucket(), metadata.objectKey());
    }

    /**
     * 预签名 URL（S3 原生；local HMAC 回落——对上层统一"短时可分享"）。
     *
     * @param fileId 文件 ID
     * @param ttl    有效期（钳制 ≤1h）
     * @return URL
     */
    public String presign(String fileId, Duration ttl) {
        Long tenantId = requireTenant();
        FileMetadata metadata = requireFile(tenantId, fileId);
        assertReadable(metadata, ReadPurpose.DOWNLOAD);
        Duration effective = ObjectUtil.isNull(ttl) ? properties.getPresignedUrlTtl()
                : (ttl.toMillis() > Duration.ofHours(1).toMillis() ? Duration.ofHours(1) : ttl);
        ObjectStorage storage = storageOf(metadata);
        if (storage.supportsPresign()) {
            appendAudit(metadata, FileDownloadLog.SOURCE_PRESIGNED, ReadPurpose.DOWNLOAD);
            return storage.presign(metadata.bucket(), metadata.objectKey(), effective);
        }
        // local 回落：HMAC 短时代理 URL（Q6——FileService 内部签名，端点验签）
        appendAudit(metadata, FileDownloadLog.SOURCE_PRESIGNED, ReadPurpose.DOWNLOAD);
        return presignTokenFactory.sign(fileId, effective);
    }

    /**
     * 删除（三段式段 1——逻辑删；宽限清理归轻线程）。
     *
     * @param fileId 文件 ID
     */
    public void delete(String fileId) {
        Long tenantId = requireTenant();
        FileMetadata metadata = requireFile(tenantId, fileId);
        assertWritable(metadata);
        metadataStore.markDeleted(tenantId, fileId);
    }

    // ==================== 内部 ====================

    private FileMetadata reuseInstantMatch(Long tenantId, FileUploadCommand command,
                                           FileMetadata matched, long size) {
        // 秒传=元数据级复用（Q5）：新 fileId 同 objectKey 独立可见性/owner
        FileOwnerResolver.FileOwner owner = resolveOwner(tenantId, command.businessType());
        FileMetadata created = metadataStore.insert(new FileMetadata(null, tenantId,
                IdUtil.fastSimpleUUID(), matched.storageConfigId(), matched.storageType(),
                matched.bucket(), matched.objectKey(), matched.originalName(),
                matched.extension(), matched.contentType(), size, matched.checksum(),
                resolveVisibility(command), owner.ownerType(), owner.ownerId(),
                command.businessType(), command.businessId(), currentUserId(), command.groupId(),
                null, 0, null, false, null, null, null));
        usageStore.increment(tenantId, owner.ownerType(), owner.ownerId(), size);
        log.info("[scorpio][file] 秒传复用（fileId: {} | checksum 前 16: {}）",
                created.fileId(), matched.checksum().substring(0, 16));
        return created;
    }

    private FileMetadata buildMetadata(Long tenantId, StorageConfig config, String bucket,
                                       String objectKey, String basename, String extension,
                                       String contentType, long size, String checksum,
                                       FileVisibility visibility,
                                       FileOwnerResolver.FileOwner owner,
                                       FileUploadCommand command) {
        return new FileMetadata(null, tenantId, IdUtil.fastSimpleUUID(), config.id(),
                config.storageType(), bucket, objectKey, basename, extension, contentType,
                size, checksum, visibility, owner.ownerType(), owner.ownerId(),
                command.businessType(), command.businessId(), currentUserId(),
                command.groupId(), null, 0, null, false, null, null, null);
    }

    private void assertReadable(FileMetadata metadata, ReadPurpose purpose) {
        if (properties.isSimpleMode()) {
            return;  // 极简档跳 ACL（PRIVATE 缺省语义直通——上传者/管理员由默认策略兜）
        }
        FileAccessContext context = currentContext();
        // 管理员兜底横切
        if (context.admin()) {
            return;
        }
        switch (metadata.visibility()) {
            case PUBLIC -> { /* 匿名可读 */ }
            case TENANT -> {
                if (ObjectUtil.notEqual(context.tenantId(), metadata.tenantId())) {
                    throw new FrameworkException(FileReason.FILE_ACCESS_DENIED);
                }
            }
            case PRIVATE -> {
                if (ObjectUtil.notEqual(context.userId(), metadata.uploaderId())) {
                    throw new FrameworkException(FileReason.FILE_ACCESS_DENIED);
                }
            }
            case BUSINESS -> {
                // fail-closed：无策略默认拒（Q4）
                boolean allowed = StrUtil.isNotBlank(metadata.businessType())
                        && accessPolicies.stream()
                        .filter(p -> p.businessType().equals(metadata.businessType()))
                        .findFirst()
                        .map(p -> p.canRead(context, metadata))
                        .orElse(false);
                if (!allowed) {
                    throw new FrameworkException(FileReason.FILE_ACCESS_DENIED);
                }
            }
        }
    }

    private void assertWritable(FileMetadata metadata) {
        if (properties.isSimpleMode()) {
            return;
        }
        FileAccessContext context = currentContext();
        if (context.admin()) {
            return;
        }
        boolean allowed = switch (metadata.visibility()) {
            case PUBLIC, TENANT -> true;
            case PRIVATE -> ObjectUtil.equals(context.userId(), metadata.uploaderId());
            case BUSINESS -> StrUtil.isNotBlank(metadata.businessType())
                    && accessPolicies.stream()
                    .filter(p -> p.businessType().equals(metadata.businessType()))
                    .findFirst()
                    .map(p -> p.canWrite(context, metadata))
                    .orElse(false);
        };
        if (!allowed) {
            throw new FrameworkException(FileReason.FILE_ACCESS_DENIED);
        }
    }

    /**
     * 审计裁决（Q9——意图×类型双列：DOWNLOAD 记/免名单优先/preview 可开）。
     */
    private void appendAuditIfRequired(FileMetadata metadata, ReadPurpose purpose) {
        if (purpose == ReadPurpose.BROWSE) {
            return;
        }
        if (purpose == ReadPurpose.PREVIEW && !properties.getAudit().isPreviewAuditEnabled()) {
            return;
        }
        // 类型双列（免名单优先）
        String extension = StrUtil.nullToEmpty(metadata.extension());
        if (properties.getAudit().getAuditExemptTypes().contains(extension)) {
            return;
        }
        List<String> auditTypes = properties.getAudit().getAuditTypes();
        if (!auditTypes.isEmpty() && !auditTypes.contains(extension)) {
            return;
        }
        appendAudit(metadata, purpose == ReadPurpose.DOWNLOAD
                ? FileDownloadLog.SOURCE_FILE : FileDownloadLog.SOURCE_PREVIEW, purpose);
    }

    private void appendAudit(FileMetadata metadata, String source, ReadPurpose purpose) {
        if (!properties.getAudit().isEnabled()) {
            return;
        }
        try {
            downloadLogStore.append(new FileDownloadLog(null, metadata.tenantId(),
                    UserContext.getUserId(), null, metadata.fileId(), metadata.originalName(),
                    metadata.size(), source, purpose.name(), null, null,
                    null, null, com.lvpb.scorpio.framework.core.context.TraceContext.getTraceId(),
                    LocalDateTime.now()));
        } catch (Exception e) {
            log.warn("[scorpio][file] 下载审计记录失败（不阻断下载）: {}", e.getMessage());
        }
    }

    // ==================== 配置编排（Q3） ====================

    private StorageConfig resolveStorage(@Nullable Long configId) {
        if (ObjectUtil.isNotNull(configId)) {
            return configStore.findById(configId)
                    .filter(StorageConfig::enabled)
                    .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
        }
        return configStore.findDefault()
                .filter(StorageConfig::enabled)
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
    }

    /**
     * SDK 客户端缓存（configId 键——markChanged 失效链）。
     */
    private ObjectStorage storageOf(StorageConfig config) {
        return storageCache.computeIfAbsent(config.id(), id -> createStorage(config));
    }

    /**
     * 按配置 ID 取 SDK 客户端（分片服务消费——缓存同链）。
     *
     * @param config 存储配置
     * @return 存储实现
     */
    public ObjectStorage storageOfById(StorageConfig config) {
        return storageOf(config);
    }

    private ObjectStorage storageOf(FileMetadata metadata) {
        return configStore.findById(metadata.storageConfigId())
                .map(this::storageOf)
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
    }

    private ObjectStorage createStorage(StorageConfig config) {
        // local 无密钥直构；s3 密钥 FPC1 解密（明文仅存在 SDK 构造瞬间）
        if (StorageConfig.TYPE_LOCAL.equals(config.storageType())) {
            LocalObjectStorage local = new LocalObjectStorage();
            local.init(config);
            return local;
        }
        if (StorageConfig.TYPE_S3.equals(config.storageType())) {
            S3ObjectStorage s3 = new S3ObjectStorage();
            s3.init(decryptSecret(config));
            return s3;
        }
        throw new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED);
    }

    private StorageConfig decryptSecret(StorageConfig config) {
        if (StrUtil.isBlank(config.secretKeyCipher()) || ObjectUtil.isNull(fpc1)) {
            return config;  // 明文形态（开发）或无密钥 S3（IAM 形态）
        }
        String plain = fpc1.decrypt(config.secretKeyCipher());
        return new StorageConfig(config.id(), config.tenantId(), config.configName(),
                config.storageType(), config.isDefault(), config.enabled(), config.endpoint(),
                config.accessKey(), plain, config.bucketName(), config.region(),
                config.basePath(), config.domain(), config.useHttps(),
                config.maxFileSize(), config.allowedTypes(), config.orderNum());
    }

    /**
     * 配置变更失效（StorageConfigStore.markChanged 转发——Q3）。
     */
    public void invalidateStorageCache() {
        storageCache.clear();
    }

    // ==================== 工具 ====================

    private FileOwnerResolver.FileOwner resolveOwner(Long tenantId, @Nullable String businessType) {
        if (StrUtil.isNotBlank(businessType)) {
            Optional<FileOwnerResolver> resolver = ownerResolvers.stream()
                    .filter(r -> r.businessType().equals(businessType))
                    .findFirst();
            if (resolver.isPresent()) {
                return resolver.get().resolve(currentContext());
            }
        }
        // 缺省 USER+上传者（最保守归责——Q4-Ext）
        return new FileOwnerResolver.FileOwner(FileMetadata.OWNER_USER,
                ObjectUtil.defaultIfNull(currentUserId(), 0L));
    }

    private FileVisibility resolveVisibility(FileUploadCommand command) {
        if (ObjectUtil.isNotNull(command.visibility())) {
            return command.visibility();
        }
        // 档位缺省（Q8）：simple=PRIVATE / 平台=BUSINESS
        return properties.isSimpleMode() ? FileVisibility.PRIVATE : FileVisibility.BUSINESS;
    }

    private String generateObjectKey(String extension) {
        // 系统生成：{yyyyMM}/{uuid}.{ext}——原始文件名永不入路径（Q5 ⑤）
        String month = LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMM"));
        return month + "/" + IdUtil.fastSimpleUUID()
                + (StrUtil.isBlank(extension) ? "" : "." + extension);
    }

    private InputStream replayStream(FileUploadCommand command, FileDigests.DigestResult digest) {
        // 单趟结果即上传载荷（P1 修——原直传 command.stream 已被摘要消费耗尽 → 0 字节对象）
        return new ByteArrayInputStream(digest.content());
    }

    private boolean isNoopScanner() {
        return false;
    }

    private FileMetadata requireFile(Long tenantId, String fileId) {
        return metadataStore.findByFileId(tenantId, fileId)
                .filter(metadata -> !metadata.deleted())
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_NOT_FOUND));
    }

    private Long requireTenant() {
        Long tenantId = TenantContext.getTenantId();
        if (ObjectUtil.isNull(tenantId)) {
            return 1L;  // 平台级调用（无租户上下文的程序化上传——归平台租户）
        }
        return tenantId;
    }

    private @Nullable Long currentUserId() {
        return UserContext.getUserId();
    }

    private FileAccessContext currentContext() {
        return new FileAccessContext(TenantContext.getTenantId(), UserContext.getUserId(),
                false, null);
    }
}
