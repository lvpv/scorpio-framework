package com.lvpb.scorpio.framework.job.config;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.config.ScorpioCoreConfiguration;
import com.lvpb.scorpio.framework.core.util.VersionUtils;
import com.lvpb.scorpio.framework.job.alarm.JobAlarmChannel;
import com.lvpb.scorpio.framework.job.alarm.JobAlarmDispatcher;
import com.lvpb.scorpio.framework.job.constant.JobConstants;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import com.lvpb.scorpio.framework.job.execute.JobConcurrentGuard;
import com.lvpb.scorpio.framework.job.execute.JobLogCleanService;
import com.lvpb.scorpio.framework.job.execute.JobReconciliationService;
import com.lvpb.scorpio.framework.job.registry.JobHandlerRegistry;
import com.lvpb.scorpio.framework.job.schedule.SchedulerManager;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import com.lvpb.scorpio.framework.job.store.memory.InMemoryJobConfigStore;
import com.lvpb.scorpio.framework.job.store.memory.InMemoryJobLogStore;
import com.lvpb.scorpio.framework.protection.lock.LockManager;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.quartz.Scheduler;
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

import java.util.List;

/**
 * job 模块自动装配（30 号规格——批 6 装配收口）。
 *
 * <p><b>对外 SPI 清单</b>（§5.2 归属声明）：JobHandler（S-Fail 语义最接近——
 * 无处理器时模块空转但可用，不炸启动：目录空=无任务可配）；JobAlarmChannel
 * （S-Default WEBHOOK+业务扩展）；JobConfigStore/JobLogStore（B-5-2 削面后
 * 纯 SPI——实现归能力中心，缺席时启动防线 {@code JOB_STORE_REQUIRED}
 * 显式失败[台账是调度链必需件]）。</p>
 *
 * <p><b>启动防线</b>（Q4）：Quartz JDBC JobStore 需 DataSource——缺席启动失败
 * （JOB_DATASOURCE_REQUIRED）；auto-ddl 13 张（Q5 用户方案）；对账自愈 +
 * 悬挂恢复 + 清理内置任务启动（Q1 评审 P1-1）。</p>
 *
 * <p><b>引擎参数经 spring.quartz 官方键</b>（评审 P2-4 核实：SB4 专用键
 * job-store-type/jdbc.initialize-schema；org.quartz.* 经 properties Map 透传）——
 * 用户直配 spring.quartz.*，本装配补 job-store-type=jdbc 的缺省引导。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration
@Import(ScorpioCoreConfiguration.class)
@ConditionalOnProperty(prefix = JobConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioJobProperties.class)
public class ScorpioJobAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioJobProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties          配置面
     */
    public ScorpioJobAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                        @NonNull ScorpioJobProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * 处理器注册目录（SPI Bean 收集——code 唯一 fail-fast）。
     *
     * @param handlers 容器内 JobHandler Bean 集
     * @return 注册目录
     */
    @Bean
    @ConditionalOnMissingBean
    public JobHandlerRegistry jobHandlerRegistry(ObjectProvider<JobHandler> handlers) {
        return new JobHandlerRegistry(handlers.orderedStream().toList());
    }

    /**
     * 调度管理薄壳（Quartz Scheduler 消费——SB starter 装配的 Bean）。
     *
     * @param scheduler       Quartz Scheduler
     * @param handlerRegistry 注册目录
     * @return 薄壳
     */
    @Bean
    @ConditionalOnMissingBean
    public SchedulerManager schedulerManager(Scheduler scheduler, JobHandlerRegistry handlerRegistry) {
        return new SchedulerManager(scheduler, handlerRegistry);
    }

    /**
     * 并发护栏（SKIP_IF_RUNNING 跨节点——protection 锁复用[Q6]）。
     *
     * @param lockManagerProvider protection 锁 Provider（可空——降级节点内防线）
     * @return 护栏
     */
    @Bean
    @ConditionalOnMissingBean
    public JobConcurrentGuard jobConcurrentGuard(
            ObjectProvider<LockManager> lockManagerProvider) {
        return new JobConcurrentGuard(lockManagerProvider.getIfAvailable());
    }

    /**
     * 告警分发器（渠道集路由——WEBHOOK 默认 + 业务 SPI 扩展[Q9]）。
     *
     * @param channels 渠道 Bean 集
     * @return 分发器
     */
    @Bean
    @ConditionalOnMissingBean
    public JobAlarmDispatcher jobAlarmDispatcher(ObjectProvider<JobAlarmChannel> channels) {
        return new JobAlarmDispatcher(channels.orderedStream().toList());
    }

    /**
     * 对账自愈服务（启动对账——评审 P1-1）。
     *
     * <p>B-5-2 修正：Store 参数经 ObjectProvider 弱化——store.mybatis 整删后
     * Store 缺席时不得在单例实例化期炸 Spring 原生异常，须让启动防线
     * （afterSingletonsInstantiated）以 {@code JOB_STORE_REQUIRED} 显式失败。</p>
     *
     * @param configStoreProvider 配置 Store Provider（可空——防线收口）
     * @param schedulerManager    调度薄壳
     * @return 服务
     */
    @Bean
    @ConditionalOnMissingBean
    public JobReconciliationService jobReconciliationService(
            ObjectProvider<JobConfigStore> configStoreProvider, SchedulerManager schedulerManager) {
        return new JobReconciliationService(configStoreProvider.getIfAvailable(), schedulerManager);
    }

    /**
     * 日志清理服务（留存三层——Q10）。
     *
     * <p>B-5-2 修正：同上 ObjectProvider 化。</p>
     *
     * @param configStoreProvider 配置 Store Provider（可空——防线收口）
     * @param logStoreProvider    日志 Store Provider（可空——防线收口）
     * @return 服务
     */
    @Bean
    @ConditionalOnMissingBean
    public JobLogCleanService jobLogCleanService(
            ObjectProvider<JobConfigStore> configStoreProvider,
            ObjectProvider<JobLogStore> logStoreProvider) {
        return new JobLogCleanService(configStoreProvider.getIfAvailable(),
                logStoreProvider.getIfAvailable(), properties);
    }

    /**
     * 业务未提供 Store 时的进程内默认。RAM 调度不要求数据源。
     *
     * @return 内存台账
     */
    @Bean
    @ConditionalOnMissingBean(JobConfigStore.class)
    public InMemoryJobConfigStore inMemoryJobConfigStore() {
        log.warn("[scorpio-job] 未发现业务 JobConfigStore，使用进程内配置台账（重启即丢）");
        return new InMemoryJobConfigStore();
    }

    /**
     * 业务未提供执行日志 Store 时的进程内默认。
     *
     * @return 内存日志
     */
    @Bean
    @ConditionalOnMissingBean(JobLogStore.class)
    public InMemoryJobLogStore inMemoryJobLogStore() {
        log.warn("[scorpio-job] 未发现业务 JobLogStore，使用进程内日志台账（重启即丢）");
        return new InMemoryJobLogStore();
    }

    /**
     * 启动收口：JDBC JobStore 才要求数据源 → Store 防线 → 对账自愈 → 悬挂恢复 → 清理任务 → 自知。
     */
    @Override
    public void afterSingletonsInstantiated() {
        String storeType = applicationContext.getEnvironment()
                .getProperty("spring.quartz.job-store-type", "memory");
        if ("jdbc".equalsIgnoreCase(storeType)
                && ObjectUtil.isNull(applicationContext.getBeanProvider(javax.sql.DataSource.class).getIfAvailable())) {
            throw new FrameworkException(JobReason.JOB_DATASOURCE_REQUIRED);
        }
        // B-5-2 防线：Store SPI 缺席（store.mybatis 已整删——实现归能力中心/业务）
        JobConfigStore configStore = applicationContext.getBeanProvider(JobConfigStore.class).getIfAvailable();
        JobLogStore logStore = applicationContext.getBeanProvider(JobLogStore.class).getIfAvailable();
        if (ObjectUtil.isNull(configStore) || ObjectUtil.isNull(logStore)) {
            throw new FrameworkException(JobReason.JOB_STORE_REQUIRED);
        }
        JobReconciliationService reconciliation =
                applicationContext.getBean(JobReconciliationService.class);

        // 悬挂恢复（Q8——UPDATE 竞争，集群各实例幂等）
        java.time.LocalDateTime before = java.time.LocalDateTime.now().minus(properties.getRecoveryTimeout());
        int recovered = logStore.recoverHanging(before);
        // 对账自愈（P1-1——三向差集）
        reconciliation.reconcile();
        // 清理内置任务挂 Quartz（JobLogCleanRunner——自调度内置 Job）
        registerCleanJobQuietly();

        JobHandlerRegistry registry = applicationContext.getBean(JobHandlerRegistry.class);
        // outbound 为 optional 依赖：类字面量会触发类加载，缺席时 NoClassDefFoundError（F23/F27 同款第四例）——
        // Class.forName(initialize=false) 探测类型不触发静态初始化，缺席走 catch 分支；在场时按类型查名
        // 兼容业务自定义 Bean 名（@ConditionalOnMissingBean 让位后的业务实现）。
        boolean outboundPresent = false;
        try {
            Class<?> clientType = Class.forName(
                    "com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient",
                    false, applicationContext.getClassLoader());
            outboundPresent = applicationContext.getBeanNamesForType(clientType, true, false).length > 0;
        } catch (ClassNotFoundException ex) {
            // outbound 模块缺席——WEBHOOK 告警降级日志（S-Degrade 语义不变）
        }
        log.info("[scorpio] job {} 已装配（处理器: {} 个 | 悬挂恢复: {} 条 | 留存: 任务级>动态全局>文件缺省 {} 天 | "
                        + "退避: {} 档 | WEBHOOK 告警: {}）",
                VersionUtils.resolveRevision(ScorpioJobAutoConfiguration.class),
                registry.size(), recovered, properties.getLogRetentionDays(),
                properties.getRetryBackoff().size(),
                outboundPresent ? "可用（outbound JOB_WEBHOOK）" : "缺席（降级日志）");
    }

    /**
     * 清理内置任务（自调度——SimpleTrigger 周期 properties.cleanupInterval；群组隔离防对账误删）。
     */
    private void registerCleanJobQuietly() {
        try {
            Scheduler scheduler = applicationContext.getBean(Scheduler.class);
            org.quartz.JobKey key = org.quartz.JobKey.jobKey("scorpio-log-clean", "__system__");
            if (ObjectUtil.isNull(scheduler.getJobDetail(key))) {
                org.quartz.JobDetail detail = org.quartz.JobBuilder.newJob(JobLogCleanRunner.class)
                        .withIdentity(key)
                        .build();
                long intervalMillis = properties.getCleanupInterval().toMillis();
                org.quartz.Trigger trigger = org.quartz.TriggerBuilder.newTrigger()
                        .withIdentity("scorpio-log-clean-trigger", "__system__")
                        .forJob(key)
                        .withSchedule(org.quartz.SimpleScheduleBuilder.simpleSchedule()
                                .withIntervalInMilliseconds(intervalMillis)
                                .repeatForever())
                        .startAt(new java.util.Date(System.currentTimeMillis() + intervalMillis))
                        .build();
                scheduler.scheduleJob(detail, trigger);
            }
        } catch (Exception e) {
            log.warn("[scorpio][job] 清理内置任务注册失败: {}", e.getMessage());
        }
    }

    /**
     * 清理内置 Job（ApplicationContext 解析组件——Quartz 实例化不走 Spring 时兜底自取）。
     */
    public static class JobLogCleanRunner implements org.quartz.Job {

        @Override
        public void execute(org.quartz.JobExecutionContext context) {
            org.quartz.Scheduler scheduler = context.getScheduler();
            try {
                Object service = scheduler.getContext().get("jobLogCleanService");
                if (service instanceof JobLogCleanService cleanService) {
                    cleanService.cleanRound();
                }
            } catch (Exception e) {
                // 清理失败下一轮重试（周期任务自愈）
            }
        }
    }
}
