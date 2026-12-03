package com.lvpb.scorpio.framework.file.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.crypto.persistence.VersionedPersistentCryptoService;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.security.FileValidator;
import com.lvpb.scorpio.framework.file.service.FileMultipartService;
import com.lvpb.scorpio.framework.file.service.FileQuotaService;
import com.lvpb.scorpio.framework.file.service.FileService;
import com.lvpb.scorpio.framework.file.service.FileUsageQueryService;
import com.lvpb.scorpio.framework.file.spi.FileAccessPolicy;
import com.lvpb.scorpio.framework.file.spi.FileOwnerResolver;
import com.lvpb.scorpio.framework.file.spi.FileScanner;
import com.lvpb.scorpio.framework.file.spi.ObjectStorage;
import com.lvpb.scorpio.framework.file.store.FileDownloadLogStore;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.SmartLifecycle;

import java.util.List;

/**
 * file 模块自动装配（31 号规格——批 7 装配收口）。
 *
 * <p><b>对外 SPI 清单</b>：ObjectStorage（S-Default local+业务 s3 Bean）/ FileAccessPolicy
 * （S-Degrade——BUSINESS 态业务注册）/ FileOwnerResolver（S-Degrade——缺省 USER）/
 * FileScanner（S-Degrade——默认 no-op）/ 五 Store（B-5-3 削面——纯 SPI，
 * 实现归能力中心，缺席时启动防线 FILE_STORE_REQUIRED 显式失败）。</p>
 *
 * <p><b>启动防线</b>：默认配置的 s3 类型但 AWS SDK 缺席 → 启动失败指引
 * （FILE_S3_SDK_REQUIRED——Q10）；simple-mode 自知明示；清理轻线程四件启动。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = FileConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioFileProperties.class)
public class ScorpioFileAutoConfiguration implements SmartInitializingSingleton, SmartLifecycle {

    /**
     * 清理线程引用（P1-13 修复：保存引用挂 SmartLifecycle 停机链——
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
     * 配额（simple-mode 跳过语义内置）。
     *
     * @param usageStoreProvider 占用 Store Provider（B-5-3——缺席防线在启动收口）
     * @return 配额
     */
    @Bean
    @ConditionalOnMissingBean
    public FileQuotaService fileQuotaService(ObjectProvider<FileUsageStore> usageStoreProvider) {
        return new FileQuotaService(usageStoreProvider.getIfAvailable(), properties);
    }

    /**
     * 文件服务（机制内核门面）。
     *
     * @param metadataStoreProvider 元数据 Store Provider（B-5-3——缺席防线在启动收口）
     * @param configStoreProvider   存储配置 Store Provider
     * @param usageStoreProvider    占用 Store Provider
     * @param downloadLogStoreProvider 下载日志 Store Provider
     * @param validator             校验器
     * @param quotaService          配额
     * @param fpc1Provider          FPC1 Provider（可空——明文形态降级）
     * @param policiesProvider      访问策略集
     * @param resolversProvider     owner 解析器集
     * @param scannerProvider       扫描器（可空——no-op 语义）
     * @return 文件服务
     */
    @Bean
    @ConditionalOnMissingBean
    public FileService fileService(ObjectProvider<FileMetadataStore> metadataStoreProvider,
                                    ObjectProvider<StorageConfigStore> configStoreProvider,
                                    ObjectProvider<FileUsageStore> usageStoreProvider,
                                    ObjectProvider<FileDownloadLogStore> downloadLogStoreProvider,
                                    FileValidator validator, FileQuotaService quotaService,
                                    ObjectProvider<VersionedPersistentCryptoService> fpc1Provider,
                                    ObjectProvider<FileAccessPolicy> policiesProvider,
                                    ObjectProvider<FileOwnerResolver> resolversProvider,
                                    ObjectProvider<FileScanner> scannerProvider) {
        return new FileService(metadataStoreProvider.getIfAvailable(), configStoreProvider.getIfAvailable(),
                usageStoreProvider.getIfAvailable(), downloadLogStoreProvider.getIfAvailable(),
                validator, quotaService, properties, fpc1Provider.getIfAvailable(),
                policiesProvider.orderedStream().toList(),
                resolversProvider.orderedStream().toList(),
                scannerProvider.getIfAvailable());
    }

    /**
     * 分片服务。
     *
     * @param sessionStoreProvider 会话 Store Provider（B-5-3——缺席防线在启动收口）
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
     * 多维查询门面（Q4-Ext——统计支持面）。
     *
     * @param usageStoreProvider    占用 Store Provider（B-5-3——缺席防线在启动收口）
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
     * S3 SDK 条件装配（AWS SDK 在场才加载——Q10 防线的一半；另一半在启动检查）。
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
    }

    /**
     * 业务未提供五 Store 时的进程内默认。能力中心 JDBC 实现在场则本 Bean 不注册。
     *
     * @return 内存台账
     */
    @Bean
    @ConditionalOnMissingBean(StorageConfigStore.class)
    public InMemoryFileLedger inMemoryFileLedger() {
        log.warn("[scorpio-file] 未发现业务 StorageConfigStore，使用进程内台账（重启即丢）");
        return new InMemoryFileLedger();
    }

    /**
     * 官方 Mybatis Store 域已整删（B-5-3 削面）。缺省由 {@link InMemoryFileLedger} 兜底，
     * 五 Store 仍缺任一则启动失败。
     */

    /**
     * 启动收口：Store 防线（B-5-3——五 Store 任一缺席 → FILE_STORE_REQUIRED）→ S3 防线
     * （默认配置 s3 但 SDK 缺席→失败）→ 清理轻线程 → 自知。
     */
    @Override
    public void afterSingletonsInstantiated() {
        // B-5-3 防线：五 Store 纯 SPI 化后不再有官方实现兜底——任一缺席即显式失败
        StorageConfigStore configStore = applicationContext.getBeanProvider(StorageConfigStore.class).getIfAvailable();
        FileMetadataStore metadataStore = applicationContext.getBeanProvider(FileMetadataStore.class).getIfAvailable();
        FileUsageStore usageStore = applicationContext.getBeanProvider(FileUsageStore.class).getIfAvailable();
        FileDownloadLogStore downloadLogStore = applicationContext.getBeanProvider(FileDownloadLogStore.class).getIfAvailable();
        FileUploadSessionStore sessionStore = applicationContext.getBeanProvider(FileUploadSessionStore.class).getIfAvailable();
        if (ObjectUtil.isNull(configStore) || ObjectUtil.isNull(metadataStore) || ObjectUtil.isNull(usageStore)
                || ObjectUtil.isNull(downloadLogStore) || ObjectUtil.isNull(sessionStore)) {
            throw new FrameworkException(FileReason.FILE_STORE_REQUIRED);
        }
        // Q10 防线：默认/启用配置为 s3 且 SDK 缺席
        boolean s3Configured = configStore.listEnabled().stream()
                .anyMatch(config -> StorageConfig.TYPE_S3.equals(config.storageType()));
        if (s3Configured && ObjectUtil.isNull(applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.file.storage.S3ObjectStorage.class).getIfAvailable())) {
            throw new FrameworkException(FileReason.FILE_S3_SDK_REQUIRED);
        }
        // 清理轻线程四件（Q8——每小时宽限+过期，5 分钟分片，每天日志）
        startCleanerThread(metadataStore, downloadLogStore);
        // 自知
        Object s3Sdk = applicationContext.getBeanProvider(
                com.lvpb.scorpio.framework.file.storage.S3ObjectStorage.class).getIfAvailable();
        log.info("[scorpio] file {} 已装配（档位: {} | 端点: {} | Store: SPI 五件齐备 | S3 SDK: {} | "
                        + "审计: 类型双列[免名单优先]·preview {} | 秒传: {} | 清理: 宽限{}/分片{}/日志{}）",
                VersionUtils.resolveRevision(ScorpioFileAutoConfiguration.class),
                properties.isSimpleMode() ? "极简[PRIVATE 缺省·跳 ACL·跳配额]" : "平台[四态+ACL+配额]",
                properties.isEndpointEnabled() ? "启用 /file/**" : "关闭（业务调 FileService）",
                ObjectUtil.isNotNull(s3Sdk) ? "在场" : "缺席（local-only）",
                properties.getAudit().isPreviewAuditEnabled() ? "记" : "不记",
                true,
                properties.getDeleteGracePeriod().toDays() + "d",
                properties.getMultipart().getActiveTimeout().toMinutes() + "min/",
                properties.getAudit().getRetention().toDays() + "d");
    }

    /**
     * 清理轻线程（单守护——宽限引用计数+过期 expireAt+分片会话+下载日志四件轮询）。
     *
     * @param metadataStore    元数据 Store（防线已校验非空——B-5-3 起作参数传入）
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
     * SmartLifecycle 停机（P1-13）：中断清理线程——context close 后不再空转。
     */
    @Override
    public void stop() {
        Thread cleaner = this.cleanerThread;
        if (ObjectUtil.isNotNull(cleaner)) {
            cleaner.interrupt();
            this.cleanerThread = null;
            log.info("[scorpio][file] 清理线程已中断（停机链执行）");
        }
    }

    @Override
    public void start() {
        // 线程在 afterSingletonsInstantiated 启动（单例齐备后才可取 Store Bean）——此处无动作
    }

    @Override
    public boolean isRunning() {
        return ObjectUtil.isNotNull(this.cleanerThread);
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
                    metadataStore.deletePhysical(metadata.tenantId(), metadata.fileId());
                    physicalDeleted++;
                } catch (Exception e) {
                    // 单条失败不阻断批次
                }
            } else {
                // 引用>0——只删这条元数据行（物理对象留着给其他引用）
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
        // B-5-3：清理线程经启动防线后运行——Store Bean 必在场，getBean 直取（防线语义收口在启动期）
        return applicationContext.getBean(StorageConfigStore.class)
                .findById(metadata.storageConfigId())
                .orElseThrow(() -> new FrameworkException(FileReason.FILE_STORAGE_CONFIG_REQUIRED));
    }
}
