package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.engine.ExcelCellFormatter;
import com.lvpb.scorpio.framework.excel.service.ExcelService;
import com.lvpb.scorpio.framework.excel.service.ExcelTaskService;
import com.lvpb.scorpio.framework.excel.spi.ExcelDataSource;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportHandler;
import com.lvpb.scorpio.framework.excel.spi.ExcelMasker;
import com.lvpb.scorpio.framework.excel.spi.ExcelSpiRegistry;
import com.lvpb.scorpio.framework.excel.spi.SyncOnlyExcelFileChannel;
import com.lvpb.scorpio.framework.excel.store.ExcelTaskStore;
import com.lvpb.scorpio.framework.excel.store.InMemoryExcelTaskStore;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskExecutor;
import com.lvpb.scorpio.framework.excel.template.ExcelTemplateGenerator;
import com.lvpb.scorpio.framework.excel.validate.ExcelValidationKernel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Excel 同步/任务档导入导出自动装配。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
@AutoConfiguration(afterName = {
        "com.lvpb.scorpio.framework.file.config.ScorpioFileAutoConfiguration",
        "com.lvpb.scorpio.framework.excel.config.ScorpioExcelCryptoBridgeConfiguration",
        "com.lvpb.scorpio.framework.excel.config.ScorpioExcelFileBridgeConfiguration"
})
@ConditionalOnProperty(prefix = ExcelConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true",
        matchIfMissing = true)
@EnableConfigurationProperties(ScorpioExcelProperties.class)
public class ScorpioExcelAutoConfiguration implements SmartInitializingSingleton, SmartLifecycle {

    private final ApplicationContext applicationContext;
    private final ScorpioExcelProperties properties;
    private volatile Thread pollerThread;

    /**
     * @param applicationContext 上下文
     * @param properties         配置
     * @param environment        环境（废弃键与 profile）
     */
    public ScorpioExcelAutoConfiguration(ApplicationContext applicationContext, ScorpioExcelProperties properties) {
        ExcelProfileSupport.requireKnownProfile(properties.getProfile());
        ExcelProfileSupport.requireKnownUnknownStrategy(properties.getUnknownColumnStrategy());
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 无其它通道时的同步占位。task 档若只剩它，启动失败。
     *
     * @return 同步占位通道
     */
    @Bean
    @ConditionalOnMissingBean(ExcelFileChannel.class)
    public ExcelFileChannel syncOnlyExcelFileChannel() {
        return new SyncOnlyExcelFileChannel();
    }

    /**
     * Handler / DataSource 索引。重复 code 在这里失败。
     *
     * @param handlers    处理器
     * @param dataSources 数据源
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean(ExcelSpiRegistry.class)
    public ExcelSpiRegistry excelSpiRegistry(ObjectProvider<ExcelImportHandler> handlers,
                                             ObjectProvider<ExcelDataSource> dataSources) {
        return new ExcelSpiRegistry(handlers.orderedStream().toList(), dataSources.orderedStream().toList());
    }

    /**
     * 同步门面。脱敏桥可空；列上有 maskType 时导出才会失败。
     *
     * @param fileChannel  文件通道
     * @param masker       脱敏桥
     * @param dictProvider 字典
     * @return 门面
     */
    @Bean
    @ConditionalOnMissingBean(ExcelService.class)
    public ExcelService excelService(ExcelFileChannel fileChannel, ObjectProvider<ExcelMasker> masker,
                                     ObjectProvider<ExcelDictProvider> dictProvider) {
        ExcelDictProvider dict = dictProvider.getIfAvailable();
        return new ExcelService(properties, fileChannel,
                new ExcelCellFormatter(masker.getIfAvailable(), dict),
                new ExcelValidationKernel(dict),
                new ExcelTemplateGenerator(dict));
    }

    /**
     * 全部单例就绪后执行启动检查。
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (ExcelProfileSupport.isTask(properties.getProfile())) {
            ExcelTaskStore store = applicationContext.getBeanProvider(ExcelTaskStore.class).getIfAvailable();
            ExcelFileChannel channel = applicationContext.getBeanProvider(ExcelFileChannel.class).getIfAvailable();
            ExcelProfileSupport.requireTaskRuntime(store, channel);
            startPollingThread(applicationContext.getBean(ExcelTaskService.class));
        }
        logSelfAwareness();
    }

    private void startPollingThread(ExcelTaskService taskService) {
        Thread poller = new Thread(() -> {
            long tick = 0;
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    Thread.sleep(30_000);
                    tick++;
                    taskService.recoverOnce();
                    if (tick % 120 == 0) {
                        taskService.cleanExpiredOnce();
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (RuntimeException ex) {
                    log.warn("[scorpio][excel] 任务轮询一轮失败: {}", ex.getMessage());
                }
            }
        }, "scorpio-excel-task-poller");
        poller.setDaemon(true);
        this.pollerThread = poller;
        poller.start();
    }

    /**
     * 按生命周期停止。
     */
    @Override
    public void stop() {
        Thread poller = this.pollerThread;
        if (Objects.nonNull(poller)) {
            poller.interrupt();
            this.pollerThread = null;
            log.info("[scorpio][excel] 任务轮询线程已中断");
        }
    }

    /**
     * 按生命周期启动。
     */
    @Override
    public void start() {
        // 轮询在单例就绪后启动
    }

    /**
     * 当前是否处于运行中。
     *
     * @return 是否满足
     */
    @Override
    public boolean isRunning() {
        return Objects.nonNull(this.pollerThread);
    }

    private void logSelfAwareness() {
        ExcelTaskStore store = applicationContext.getBeanProvider(ExcelTaskStore.class).getIfAvailable();
        ExcelFileChannel channel = applicationContext.getBeanProvider(ExcelFileChannel.class).getIfAvailable();
        ExcelSpiRegistry registry = applicationContext.getBean(ExcelSpiRegistry.class);
        boolean dict = Objects.nonNull(applicationContext.getBeanProvider(ExcelDictProvider.class).getIfAvailable());
        boolean masker = Objects.nonNull(applicationContext.getBeanProvider(ExcelMasker.class).getIfAvailable());
        log.info("[scorpio] excel 已装配（profile={} | taskStore={} | channel={} | 数据源={} | 处理器={} | 字典={} | 脱敏={}）",
                ExcelProfileSupport.normalizeProfile(properties.getProfile()),
                Objects.isNull(store) ? "无" : store.getClass().getSimpleName(),
                Objects.nonNull(channel) && channel.supportsTaskArtifacts()
                        ? channel.getClass().getSimpleName() : "sync-only",
                registry.dataSourceCount(), registry.handlerCount(),
                dict ? "已注册" : "无",
                masker ? "已桥接" : "无");
    }

    /**
     * task 档才装配的线程池、内存 Store、执行器与轮询配套服务。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Slf4j
    @Configuration(proxyBeanMethods = false)
    @org.springframework.context.annotation.Conditional(ExcelTaskProfileCondition.class)
    static class TaskConfiguration {

        /**
         * @return 任务工作线程池
         */
        @Bean(name = "scorpioExcelTaskWorkerPool", destroyMethod = "shutdown")
        @ConditionalOnMissingBean(name = "scorpioExcelTaskWorkerPool")
        public ExecutorService scorpioExcelTaskWorkerPool() {
            return Executors.newFixedThreadPool(2, runnable -> {
                Thread thread = new Thread(runnable, "scorpio-excel-task-worker");
                thread.setDaemon(true);
                return thread;
            });
        }

        /**
         * 没有其它 Store 时注册进程内实现并打 WARN。
         *
         * @return 内存 Store
         */
        @Bean
        @ConditionalOnMissingBean(ExcelTaskStore.class)
        public ExcelTaskStore inMemoryExcelTaskStore() {
            log.warn("[scorpio][excel] profile=task 且未发现 ExcelTaskStore，已注册 InMemoryExcelTaskStore。"
                    + "进程内实现会随重启丢失，生产请提供持久 Store");
            return new InMemoryExcelTaskStore();
        }

        /**
         * @param taskStore                   任务 Store
         * @param excelService                同步门面
         * @param fileChannel                 文件通道
         * @param excelProperties             配置
         * @param scorpioExcelTaskWorkerPool  工作线程池
         * @param eventPublisher              事件发布器
         * @param registry                    SPI 注册表
         * @return 执行器
         */
        @Bean
        @ConditionalOnMissingBean(ExcelTaskExecutor.class)
        public ExcelTaskExecutor excelTaskExecutor(ExcelTaskStore taskStore, ExcelService excelService,
                                                   ExcelFileChannel fileChannel,
                                                   ScorpioExcelProperties excelProperties,
                                                   ExecutorService scorpioExcelTaskWorkerPool,
                                                   ApplicationEventPublisher eventPublisher,
                                                   ExcelSpiRegistry registry) {
            return new ExcelTaskExecutor(taskStore, excelService, fileChannel, excelProperties,
                    scorpioExcelTaskWorkerPool, eventPublisher, registry);
        }

        /**
         * @param taskStore       任务 Store
         * @param taskExecutor    执行器
         * @param fileChannel     文件通道
         * @param excelProperties 配置
         * @param registry        SPI 注册表
         * @return 任务服务
         */
        @Bean
        @ConditionalOnMissingBean(ExcelTaskService.class)
        public ExcelTaskService excelTaskService(ExcelTaskStore taskStore, ExcelTaskExecutor taskExecutor,
                                                 ExcelFileChannel fileChannel, ScorpioExcelProperties excelProperties,
                                                 ExcelSpiRegistry registry) {
            return new ExcelTaskService(taskStore, taskExecutor, fileChannel, excelProperties, registry);
        }
    }
}
