package com.lvpb.scorpio.framework.excel.config;

import com.lvpb.scorpio.framework.excel.template.ExcelTemplateGenerator;
import com.lvpb.scorpio.framework.excel.validate.ExcelValidationKernel;
import com.lvpb.scorpio.framework.excel.spi.ExcelDataSource;
import com.lvpb.scorpio.framework.excel.engine.ExcelCellFormatter;
import com.lvpb.scorpio.framework.excel.spi.ExcelImportHandler;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService;
import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import com.lvpb.scorpio.framework.excel.exception.ExcelReason;
import com.lvpb.scorpio.framework.excel.service.ExcelService;
import com.lvpb.scorpio.framework.excel.service.ExcelTaskService;
import com.lvpb.scorpio.framework.excel.spi.ExcelDictProvider;
import com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel;
import com.lvpb.scorpio.framework.excel.spi.SyncOnlyExcelFileChannel;
import com.lvpb.scorpio.framework.excel.store.ExcelColumnStore;
import com.lvpb.scorpio.framework.excel.store.ExcelConfigStore;
import com.lvpb.scorpio.framework.excel.store.ExcelTaskStore;
import com.lvpb.scorpio.framework.excel.task.ExcelTaskExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.SmartLifecycle;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * excel 模块自动装配（32 号批 7 装配收口——三开关联动）。
 *
 * <p><b>三档场景矩阵</b>（Q1 裁决——mask/permission/task 三件独立开关各自缺省 false）：</p>
 * <ul>
 *   <li><b>A 纯导入导出</b>（全 false）：基础面装配（引擎/校验/模板/门面）——
 *       零表零负担，注解式+编程式+导入 SPI 全可用；</li>
 *   <li><b>B/C 治理</b>（mask/permission 任一 true）：+配置两 Store（注册式动态
 *       导出随配置链解锁）；</li>
 *   <li><b>D 任务</b>（task true）：+任务 Store/执行器/任务服务/专用线程池/
 *       轮询兜底线程。</li>
 * </ul>
 *
 * <p><b>启动防线</b>（S3 式——file 的 Q10 防线同款第三模块）：治理/任务开关
 * 开启但 Store 缺席 → 显式报错指引（不静默降级——显式优于隐式。B-5-4 削面后
 * Store 实现归能力中心 CenterExcel*Store——官方 store.mybatis 已整删）。
 * <b>自知</b>：启动日志报档位/Store/数据源/处理器/字典四件在位形态。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration(afterName = "com.lvpb.scorpio.framework.file.config.ScorpioFileAutoConfiguration")
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = ExcelConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioExcelProperties.class)
public class ScorpioExcelAutoConfiguration implements SmartInitializingSingleton, SmartLifecycle {

    /**
     * 轮询线程引用（P1-14 修复：保存引用挂 SmartLifecycle 停机链——
     * 此前裸 daemon 线程无人持有引用无 interrupt 路径，context close 后
     * 继续空转并经闭包持有已关闭的 TaskService）
     */
    private volatile Thread pollerThread;


    private final ApplicationContext applicationContext;
    private final ScorpioExcelProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties         配置面（三开关）
     */
    public ScorpioExcelAutoConfiguration(ApplicationContext applicationContext,
                                         ScorpioExcelProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 同步档缺省通道（无 file 时占位——仅支撑同步字节导出/导入；任务产物动作拒绝）。
     *
     * <p>file 在场时由 {@link ScorpioExcelFileBridgeConfiguration} 优先装配真实桥。</p>
     *
     * @return 同步占位通道
     */
    @Bean
    @ConditionalOnMissingBean(ExcelFileChannel.class)
    public ExcelFileChannel syncOnlyExcelFileChannel() {
        return new SyncOnlyExcelFileChannel();
    }

    /**
     * 基础面门面（A 场景即得——四内核内聚构造，业务可整体覆盖 ExcelService）。
     *
     * @param fileChannel         文件通道（file 桥或同步占位）
     * @param desensitizeProvider crypto 脱敏（可空——降级原值）
     * @param dictProvider        字典提供者（可空——降级原值）
     * @return excel 门面
     */
    @Bean
    @ConditionalOnMissingBean(ExcelService.class)
    public ExcelService excelService(com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel fileChannel,
                                     ObjectProvider<DesensitizeService> desensitizeProvider,
                                     ObjectProvider<ExcelDictProvider> dictProvider) {
        return new ExcelService(properties, fileChannel,
                new ExcelCellFormatter(
                        properties, desensitizeProvider.getIfAvailable(), dictProvider.getIfAvailable()),
                new ExcelValidationKernel(
                        dictProvider.getIfAvailable()),
                new ExcelTemplateGenerator(
                        dictProvider.getIfAvailable()));
    }

    /**
     * 任务链域（task-enabled 开启——线程池/执行器/任务服务）。
     */
    @Slf4j
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnProperty(prefix = ExcelConstants.CONFIG_PREFIX, name = "task-enabled", havingValue = "true")
    static class TaskConfiguration {

        /**
         * 专用线程池（@EventListener 消费——事件直发的执行面；守护线程随 JVM 退）。
         *
         * @return 线程池
         */
        @Bean(destroyMethod = "shutdown")
        public ExecutorService scorpioExcelTaskWorkerPool() {
            return Executors.newFixedThreadPool(2, runnable -> {
                Thread thread = new Thread(runnable, "scorpio-excel-task-worker");
                thread.setDaemon(true);
                return thread;
            });
        }

        /**
         * 任务执行器（配置两 Store 随任务档同装配——链路完整；Store 缺席
         * [mybatis 不在场]时显式报错而非模糊依赖缺失）。
         *
         * @param taskStoreProvider   任务 Store Provider
         * @param configStoreProvider 配置 Store Provider
         * @param columnStoreProvider 列配置 Store Provider
         * @param excelService        excel 门面
         * @param fileService         文件服务
         * @param workerPool          专用线程池
         * @param eventPublisher      事件发布器
         * @param dataSources         数据源 SPI 集
         * @param handlers            导入处理器 SPI 集
         * @param excelProperties     配置面
         * @return 执行器
         */
        @Bean
        @ConditionalOnMissingBean(ExcelTaskExecutor.class)
        public ExcelTaskExecutor excelTaskExecutor(
                ObjectProvider<ExcelTaskStore> taskStoreProvider,
                ObjectProvider<ExcelConfigStore> configStoreProvider,
                ObjectProvider<ExcelColumnStore> columnStoreProvider,
                ExcelService excelService,
                com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel fileChannel,
                ExecutorService scorpioExcelTaskWorkerPool,
                org.springframework.context.ApplicationEventPublisher eventPublisher,
                ObjectProvider<ExcelDataSource> dataSources,
                ObjectProvider<ExcelImportHandler> handlers,
                ScorpioExcelProperties excelProperties) {
            ExcelTaskStore taskStore = taskStoreProvider.getIfAvailable();
            if (ObjectUtil.isNull(taskStore)) {
                throw new FrameworkException(ExcelReason.EXCEL_TASK_STORE_REQUIRED);
            }
            ExcelConfigStore configStore = configStoreProvider.getIfAvailable();
            ExcelColumnStore columnStore = columnStoreProvider.getIfAvailable();
            if (ObjectUtil.isNull(configStore) || ObjectUtil.isNull(columnStore)) {
                throw new FrameworkException(ExcelReason.EXCEL_CONFIG_STORE_REQUIRED);
            }
            return new ExcelTaskExecutor(taskStore, configStore, columnStore,
                    excelService, fileChannel, excelProperties, scorpioExcelTaskWorkerPool,
                    eventPublisher,
                    dataSources.orderedStream().toList(),
                    handlers.orderedStream().toList());
        }

        /**
         * 任务链门面。
         *
         * @param taskStoreProvider 任务 Store Provider（防线同执行器）
         * @param taskExecutor      任务执行器
         * @param fileService       文件服务
         * @param excelProperties   配置面
         * @return 任务服务
         */
        @Bean
        @ConditionalOnMissingBean(ExcelTaskService.class)
        public ExcelTaskService excelTaskService(ObjectProvider<ExcelTaskStore> taskStoreProvider,
                                                 ExcelTaskExecutor taskExecutor,
                                                 com.lvpb.scorpio.framework.excel.spi.ExcelFileChannel fileChannel,
                                                 ScorpioExcelProperties excelProperties) {
            ExcelTaskStore taskStore = taskStoreProvider.getIfAvailable();
            if (ObjectUtil.isNull(taskStore)) {
                throw new FrameworkException(ExcelReason.EXCEL_TASK_STORE_REQUIRED);
            }
            return new ExcelTaskService(taskStore, taskExecutor, fileChannel, excelProperties);
        }
    }

    /**
     * 启动收口：治理档防线（开关开但 Store 缺席）→ 轮询兜底线程 → 自知。
     */
    @Override
    public void afterSingletonsInstantiated() {
        boolean governanceOn = properties.isMaskEnabled() || properties.isPermissionEnabled();
        if (governanceOn && ObjectUtil.isNull(applicationContext.getBeanProvider(ExcelConfigStore.class).getIfAvailable())) {
            throw new FrameworkException(ExcelReason.EXCEL_CONFIG_STORE_REQUIRED);
        }
        if (properties.isTaskEnabled()) {
            startPollingThread(applicationContext.getBean(ExcelTaskService.class));
        }
        logSelfAwareness();
    }

    /**
     * 轮询兜底轻线程（30s 一轮 PENDING 补认领+RUNNING 僵死置败；每小时过期清理）。
     */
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
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (Exception e) {
                    // 兜底轮永不抛（下一轮自愈）
                }
            }
        }, "scorpio-excel-task-poller");
        poller.setDaemon(true);
        this.pollerThread = poller;
        poller.start();
    }

    /**
     * SmartLifecycle 停机（P1-14）：中断轮询线程——context close 后不再空转。
     */
    @Override
    public void stop() {
        Thread poller = this.pollerThread;
        if (ObjectUtil.isNotNull(poller)) {
            poller.interrupt();
            this.pollerThread = null;
            log.info("[scorpio][excel] 任务轮询线程已中断（停机链执行）");
        }
    }

    @Override
    public void start() {
        // 线程在 afterSingletonsInstantiated 启动（单例齐备后才可取 TaskService Bean）——此处无动作
    }

    @Override
    public boolean isRunning() {
        return ObjectUtil.isNotNull(this.pollerThread);
    }

    /**
     * 自知（启动日志——档位/Store/数据源/处理器/字典四件在位形态）。
     */
    private void logSelfAwareness() {
        Object configStore = applicationContext.getBeanProvider(ExcelConfigStore.class).getIfAvailable();
        Object taskStore = applicationContext.getBeanProvider(ExcelTaskStore.class).getIfAvailable();
        List<ExcelDataSource> dataSources =
                applicationContext.getBeanProvider(ExcelDataSource.class)
                        .orderedStream().toList();
        List<ExcelImportHandler> handlers =
                applicationContext.getBeanProvider(ExcelImportHandler.class)
                        .orderedStream().toList();
        log.info("[scorpio] excel {} 已装配（档位: {}{}{} | 配置 Store: {} | 任务: {} | "
                        + "数据源: {} 个 | 处理器: {} 个 | 字典: {} | 分批导入: {}）",
                VersionUtils.resolveRevision(ScorpioExcelAutoConfiguration.class),
                properties.isMaskEnabled() ? "脱敏" : "",
                properties.isPermissionEnabled() ? "+字段权限" : "",
                properties.isTaskEnabled() ? "+异步任务" : "（纯同步 A 场景）",
                ObjectUtil.isNotNull(configStore) ? "SPI 在位" : "缺席（治理档未开）",
                ObjectUtil.isNotNull(taskStore) ? "启用（事件+轮询双通道）" : "未启用",
                dataSources.size(), handlers.size(),
                ObjectUtil.isNotNull(applicationContext.getBeanProvider(ExcelDictProvider.class).getIfAvailable())
                        ? "已注册" : "缺席（降级原值）",
                properties.isBatchImportEnabled() ? "超限自动切批" : "超限拒绝");
    }
}
