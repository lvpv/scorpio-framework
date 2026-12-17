package com.lvpb.scorpio.framework.file.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.spi.StorageSecretDecryptor;
import com.lvpb.scorpio.framework.file.security.FileValidator;
import com.lvpb.scorpio.framework.file.service.FileMultipartService;
import com.lvpb.scorpio.framework.file.service.FileQuotaService;
import com.lvpb.scorpio.framework.file.service.FileService;
import com.lvpb.scorpio.framework.file.service.FileTicketService;
import com.lvpb.scorpio.framework.file.service.FileUsageQueryService;
import com.lvpb.scorpio.framework.file.spi.AttachedAccessCallback;
import com.lvpb.scorpio.framework.file.spi.CdnPurge;
import com.lvpb.scorpio.framework.file.spi.FileScanner;
import com.lvpb.scorpio.framework.file.spi.ObjectStorageFactory;
import com.lvpb.scorpio.framework.file.storage.DelegatingObjectStorageFactory;
import com.lvpb.scorpio.framework.file.storage.LocalObjectStorageFactory;
import com.lvpb.scorpio.framework.file.storage.S3ObjectStorageFactory;
import com.lvpb.scorpio.framework.file.store.FileBlobStore;
import com.lvpb.scorpio.framework.file.store.FileDownloadLogStore;
import com.lvpb.scorpio.framework.file.store.FileGrantStore;
import com.lvpb.scorpio.framework.file.store.FileMetadataStore;
import com.lvpb.scorpio.framework.file.store.FileUploadSessionStore;
import com.lvpb.scorpio.framework.file.store.FileUsageStore;
import com.lvpb.scorpio.framework.file.store.StorageConfig;
import com.lvpb.scorpio.framework.file.store.StorageConfigStore;
import com.lvpb.scorpio.framework.file.store.memory.InMemoryFileLedger;
import com.lvpb.scorpio.framework.file.constant.FileConstants;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.env.Environment;

import java.util.List;
import java.util.Objects;

/**
 * 文件存储、校验与台账自动装配。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = FileConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioFileProperties.class)
public class ScorpioFileAutoConfiguration implements SmartInitializingSingleton, SmartLifecycle {

    /**
     * 清理线程引用（保存引用挂 SmartLifecycle 停机链
     * 此前裸 daemon 线程无人持有引用无 interrupt 路径，context close 后
     * 继续空转并经闭包持有已关闭的 Store/上下文）
     */
    private volatile Thread cleanerThread;


    private final ApplicationContext applicationContext;
    private final ScorpioFileProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties          配置面
     */
    public ScorpioFileAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                         @NonNull ScorpioFileProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 校验器（五防线——纯函数）。
     *
     * @return 校验器
     */
    @Bean
    @ConditionalOnMissingBean
    public FileValidator fileValidator() {
        return new FileValidator(properties);
    }

    /**
     * 配额（governance 关闭则跳过汇总；单文件上限仍在）。
     *
     * @param usageStoreProvider 占用 Store Provider。缺席时由启动检查失败
     * @return 配额
     */
    @Bean
    @ConditionalOnMissingBean
    public FileQuotaService fileQuotaService(ObjectProvider<FileUsageStore> usageStoreProvider) {
        return new FileQuotaService(usageStoreProvider.getIfAvailable(), properties);
    }

    /**
     * 存储工厂（local + s3）。
     *
     * @return 工厂
     */
    @Bean
    @ConditionalOnMissingBean(DelegatingObjectStorageFactory.class)
    public DelegatingObjectStorageFactory objectStorageFactory(ObjectProvider<S3ObjectStorageFactory> s3Provider) {
        List<ObjectStorageFactory> factories = new java.util.ArrayList<>();
        factories.add(new LocalObjectStorageFactory());
        s3Provider.ifAvailable(factories::add);
        return new DelegatingObjectStorageFactory(factories);
    }

    /**
     * 装配 CDN 清理。
     *
     * @return 结果
     */
    @Bean
    @ConditionalOnMissingBean
    public CdnPurge cdnPurge() {
        return url -> {
        };
    }

    /**
     * 短票。
     *
     * @param metadataStoreProvider 元数据
     * @param grantStoreProvider    授权
     * @return 短票服务
     */
    @Bean
    @ConditionalOnMissingBean
    public FileTicketService fileTicketService(ObjectProvider<FileMetadataStore> metadataStoreProvider,
                                               ObjectProvider<FileGrantStore> grantStoreProvider) {
        return new FileTicketService(metadataStoreProvider.getIfAvailable(),
                grantStoreProvider.getIfAvailable(), properties);
    }

    /**
     * 文件服务。
     *
     * @param metadataStoreProvider    元数据
     * @param configStoreProvider      存储配置
     * @param usageStoreProvider       占用
     * @param downloadLogStoreProvider 审计
     * @param blobStoreProvider        内容块
     * @param grantStoreProvider       授权
     * @param validator                校验器
     * @param quotaService             配额
     * @param secretDecryptorProvider  密钥解密（crypto 桥）
     * @param scannerProvider          扫描器
     * @param storageFactory           存储工厂
     * @param ticketService            短票
     * @return 文件服务
     */
    @Bean
    @ConditionalOnMissingBean
    public FileService fileService(ObjectProvider<FileMetadataStore> metadataStoreProvider,
                                    ObjectProvider<StorageConfigStore> configStoreProvider,
                                    ObjectProvider<FileUsageStore> usageStoreProvider,
                                    ObjectProvider<FileDownloadLogStore> downloadLogStoreProvider,
                                    ObjectProvider<FileBlobStore> blobStoreProvider,
                                    ObjectProvider<FileGrantStore> grantStoreProvider,
                                    FileValidator validator, FileQuotaService quotaService,
                                    ObjectProvider<StorageSecretDecryptor> secretDecryptorProvider,
                                    ObjectProvider<FileScanner> scannerProvider,
                                    DelegatingObjectStorageFactory storageFactory,
                                    FileTicketService ticketService,
                                    ObjectProvider<AttachedAccessCallback> attachedProvider,
                                    ObjectProvider<CdnPurge> cdnProvider) {
        FileService service = new FileService(metadataStoreProvider.getIfAvailable(), configStoreProvider.getIfAvailable(),
                usageStoreProvider.getIfAvailable(), downloadLogStoreProvider.getIfAvailable(),
                blobStoreProvider.getIfAvailable(), grantStoreProvider.getIfAvailable(),
                validator, quotaService, properties, secretDecryptorProvider.getIfAvailable(),
                scannerProvider.getIfAvailable(), storageFactory, ticketService);
        service.bindExtensions(attachedProvider.orderedStream().toList(), cdnProvider.getIfAvailable());
        return service;
    }

    /**
     * 分片服务。
     *
     * @param sessionStoreProvider 会话 Store Provider。缺席时由启动检查失败
     * @param metadataStoreProvider 元数据 Store Provider
     * @param configStoreProvider  存储配置 Store Provider
     * @param fileService          文件服务
     * @return 分片服务
     */
    @Bean
    @ConditionalOnMissingBean
    public FileMultipartService fileMultipartService(ObjectProvider<FileUploadSessionStore> sessionStoreProvider,
                                                      ObjectProvider<FileMetadataStore> metadataStoreProvider,
                                                      ObjectProvider<StorageConfigStore> configStoreProvider,
                                                      FileService fileService) {
        return new FileMultipartService(sessionStoreProvider.getIfAvailable(),
                metadataStoreProvider.getIfAvailable(), configStoreProvider.getIfAvailable(),
                fileService, properties);
    }

    /**
     * 多维查询门面（统计支持面）。
     *
     * @param usageStoreProvider    占用 Store Provider。缺席时由启动检查失败
     * @param metadataStoreProvider 元数据 Store Provider
     * @return 门面
     */
    @Bean
    @ConditionalOnMissingBean
    public FileUsageQueryService fileUsageQueryService(ObjectProvider<FileUsageStore> usageStoreProvider,
                                                        ObjectProvider<FileMetadataStore> metadataStoreProvider) {
        return new FileUsageQueryService(usageStoreProvider.getIfAvailable(),
                metadataStoreProvider.getIfAvailable());
    }

    /**
     * S3 SDK 条件装配（AWS SDK 在场才加载——防线的一半；另一半在启动检查）。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Slf4j
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "software.amazon.awssdk.services.s3.S3Client")
    static class S3SdkConfiguration {

        /**
         * S3 存储实现 Bean（业务/装配消费——StorageConfigStore 读配置后 FileService
         * 经 storageOf 构造；本 Bean 主要提供"SDK 在场"的装配面标记与测试注入）。
         *
         * @return S3 实现
         */
        @Bean
        @ConditionalOnMissingBean(com.lvpb.scorpio.framework.file.storage.S3ObjectStorage.class)
        public com.lvpb.scorpio.framework.file.storage.S3ObjectStorage s3ObjectStorage() {
            return new com.lvpb.scorpio.framework.file.storage.S3ObjectStorage();
        }

        /**
         * 装配 S3 对象存储工厂。
         *
         * @return 结果
         */
        @Bean
        @ConditionalOnMissingBean
        public S3ObjectStorageFactory s3ObjectStorageFactory() {
            return new S3ObjectStorageFactory();
        }
    }

    /**
     * 仅显式 {@code profile=library} 且无业务 Store 时提供进程内台账（测试 / 演示）。
     * path 档不注册。ops 后置刀再开独立条件。
     *
     * @return 内存台账
     */
    @Bean
    @ConditionalOnProperty(prefix = FileConstants.CONFIG_PREFIX, name = "profile", havingValue = "library")
    @ConditionalOnMissingBean({
            StorageConfigStore.class,
            FileMetadataStore.class,
            FileUsageStore.class,
            FileDownloadLogStore.class,
            FileUploadSessionStore.class,
            FileGrantStore.class,
            FileBlobStore.class
    /**
     * 返回入Memory文件Ledger。
     *
     * @return 结果
     */
    })
    public InMemoryFileLedger inMemoryFileLedger() {
        log.warn("[scorpio-file] profile=library 且无 JDBC Store，使用进程内台账（重启即丢）");
        return new InMemoryFileLedger(properties.resolvedBasePath());
    }

    /**
     * 启动收口：旧键 → profile 解析 → path 跳过 Store；library 齐备 Store → 清理线程。
     */
    @Override
    public void afterSingletonsInstantiated() {
        Environment env = applicationContext.getEnvironment();
        FileProfileSupport.rejectLegacyKeys(env);

        StorageConfigStore configStore = applicationContext.getBeanProvider(StorageConfigStore.class).getIfAvailable();
        FileMetadataStore metadataStore = applicationContext.getBeanProvider(FileMetadataStore.class).getIfAvailable();
        FileUsageStore usageStore = applicationContext.getBeanProvider(FileUsageStore.class).getIfAvailable();
        FileDownloadLogStore downloadLogStore = applicationContext.getBeanProvider(FileDownloadLogStore.class).getIfAvailable();
        FileUploadSessionStore sessionStore = applicationContext.getBeanProvider(FileUploadSessionStore.class).getIfAvailable();
        FileBlobStore blobStore = applicationContext.getBeanProvider(FileBlobStore.class).getIfAvailable();
        FileGrantStore grantStore = applicationContext.getBeanProvider(FileGrantStore.class).getIfAvailable();

        boolean hasLedger = Objects.nonNull(configStore) || Objects.nonNull(metadataStore)
                || Objects.nonNull(usageStore) || Objects.nonNull(downloadLogStore)
                || Objects.nonNull(sessionStore) || Objects.nonNull(blobStore)
                || Objects.nonNull(grantStore);

        String profile = FileProfileSupport.resolveAndApply(properties, hasLedger);

        if (properties.isPathLike()) {
            Object s3Sdk = applicationContext.getBeanProvider(
                    com.lvpb.scorpio.framework.file.storage.S3ObjectStorage.class).getIfAvailable();
            log.info("[scorpio] file 已装配（profile: {} | base: {} | domain: {} | prefix: {} | exposure: {} | S3 SDK: {}）",
                    profile,
                    properties.resolvedBasePath(),
                    properties.resolvedDomain(),
                    properties.resolvedPublicPathPrefix(),
                    properties.getExposure(),
                    Objects.nonNull(s3Sdk) ? "在场" : "缺席");
            return;
        }

        if (Objects.isNull(configStore) || Objects.isNull(metadataStore) || Objects.isNull(usageStore)
                || Objects.isNull(downloadLogStore) || Objects.isNull(sessionStore)
                || Objects.isNull(blobStore) || Objects.isNull(grantStore)) {
            throw new FrameworkException(FileReason.FILE_STORE_REQUIRED);
        }
        if (properties.isDurablePersistence()
                && !applicationContext.getBeansOfType(InMemoryFileLedger.class).isEmpty()) {
            log.warn("[scorpio-file] persistence=durable 但当前仍是进程内台账，重启即丢；请注册 JDBC Store");
        }
        boolean s3Configured = configStore.listEnabled().stream()
                .anyMatch(config -> StorageConfig.TYPE_S3.equals(config.storageType()));
        if (s3Configured && Objects.isNull(applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.file.storage.S3ObjectStorage.class).getIfAvailable())) {
            throw new FrameworkException(FileReason.FILE_S3_SDK_REQUIRED);
        }
        startCleanerThread(metadataStore, downloadLogStore);
        Object s3Sdk = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.file.storage.S3ObjectStorage.class).getIfAvailable();
        log.info("[scorpio] file 已装配（profile: {} | persistence: {} | governance: {} | HTTP: 无 | S3 SDK: {} | "
                        + "清理: 宽限{}/分片{}/日志{}）",
                profile,
                properties.getPersistence(),
                properties.isGovernance(),
                Objects.nonNull(s3Sdk) ? "在场" : "缺席（local-only）",
                properties.getDeleteGracePeriod().toDays() + "d",
                properties.getMultipart().getActiveTimeout().toMinutes() + "min/",
                properties.getAudit().getRetention().toDays() + "d");
    }

    /**
     * 清理轻线程（单守护——宽限引用计数+过期 expireAt+分片会话+下载日志四件轮询）。
     *
     * @param metadataStore    元数据 Store。启动检查通过后不为空
     * @param downloadLogStore 下载日志 Store（同上）
     */
    private void startCleanerThread(FileMetadataStore metadataStore, FileDownloadLogStore downloadLogStore) {
        FileMultipartService multipartService = applicationContext.getBean(FileMultipartService.class);
        Thread cleaner = new Thread(() -> {
            long minute = 0;
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    Thread.sleep(60_000);
                    minute++;
                    // 每 5 分钟：分片回收
                    if (minute % 5 == 0) {
                        multipartService.recycleRound();
                    }
                    // 每小时：宽限对象（引用计数三段式段 3）+ 过期文件
                    if (minute % 60 == 0) {
                        cleanGraceExpired(metadataStore);
                        cleanExpiredFiles(metadataStore);
                    }
                    // 每天：下载日志留存
                    if (minute % (60 * 24) == 0) {
                        downloadLogStore.cleanExpired(java.time.LocalDateTime.now()
                                .minus(properties.getAudit().getRetention()), 500);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (Exception e) {
                    // 清理轮永不抛（下一轮自愈）
                }
            }
        }, "scorpio-file-cleaner");
        cleaner.setDaemon(true);
        this.cleanerThread = cleaner;
        cleaner.start();
        log.info("[scorpio][file] 清理线程已启动（5 分钟分片/每小时宽限过期/每天日志留存）");
    }

    /**
     * SmartLifecycle 停机：中断清理线程——context close 后不再空转。
     */
    @Override
    public void stop() {
        Thread cleaner = this.cleanerThread;
        if (Objects.nonNull(cleaner)) {
            cleaner.interrupt();
            this.cleanerThread = null;
            log.info("[scorpio][file] 清理线程已中断（停机链执行）");
        }
    }

    /**
     * 按生命周期启动。
     */
    @Override
    public void start() {
        // 线程在 afterSingletonsInstantiated 启动（单例齐备后才可取 Store Bean）——此处无动作
    }

    /**
     * 当前是否处于运行中。
     *
     * @return 是否满足
     */
    @Override
    public boolean isRunning() {
        return Objects.nonNull(this.cleanerThread);
    }

    /**
     * 宽限到期对象回收（段 3——引用计数=0 才删物理）。
     */
    private void cleanGraceExpired(FileMetadataStore metadataStore) {
        var candidates = metadataStore.listGraceExpired(
                java.time.LocalDateTime.now().minus(properties.getDeleteGracePeriod()), 100);
        int physicalDeleted = 0;
        for (var metadata : candidates) {
            if (metadataStore.countActiveReferences(metadata.tenantId(), metadata.objectKey()) == 0) {
                try {
                    applicationContext.getBean(FileService.class)
                            .storageOfById(findConfig(metadata))
                            .delete(metadata.bucket(), metadata.objectKey());
                    FileBlobStore blobs = applicationContext.getBeanProvider(FileBlobStore.class).getIfAvailable();
                    if (Objects.nonNull(blobs) && Objects.nonNull(metadata.blobId())) {
                        blobs.findBlobById(metadata.blobId()).ifPresent(blob -> {
                            if (blob.refCount() <= 0) {
                                blobs.delete(blob.id());
                            }
                        });
                    }
                    metadataStore.deletePhysical(metadata.tenantId(), metadata.fileId());
                    physicalDeleted++;
                } catch (Exception e) {
                    // 单条失败不阻断批次
                }
            } else {
                metadataStore.deletePhysical(metadata.tenantId(), metadata.fileId());
            }
        }
        if (physicalDeleted > 0) {
            log.info("[scorpio][file] 宽限回收 {} 条（引用计数=0 物理删）", physicalDeleted);
        }
    }

    /**
     * expireAt 到期清理（临时/导出文件——逻辑删走宽限链）。
     */
    private void cleanExpiredFiles(FileMetadataStore metadataStore) {
        metadataStore.listExpired(java.time.LocalDateTime.now(), 100)
                .forEach(metadata -> metadataStore.markDeleted(metadata.tenantId(), metadata.fileId()));
    }

    private StorageConfig findConfig(com.lvpb.scorpio.framework.file.store.FileMetadata metadata) {
        // 启动检查通过后存储 Bean 一定存在，这里直接取
        return applicationContext.getBean(StorageConfigStore.class)
                .findById(metadata.storageConfigId())
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
    }
}
