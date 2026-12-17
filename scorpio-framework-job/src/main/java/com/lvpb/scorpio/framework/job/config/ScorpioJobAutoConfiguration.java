package com.lvpb.scorpio.framework.job.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.alarm.JobAlarmChannel;
import com.lvpb.scorpio.framework.job.alarm.JobAlarmDispatcher;
import com.lvpb.scorpio.framework.job.alarm.WebhookJobAlarmChannel;
import com.lvpb.scorpio.framework.job.constant.JobConstants;
import com.lvpb.scorpio.framework.job.exception.JobReason;
import com.lvpb.scorpio.framework.job.execute.JobLogCleanService;
import com.lvpb.scorpio.framework.job.execute.JobReconciliationService;
import com.lvpb.scorpio.framework.job.execute.JobSkipTriggerListener;
import com.lvpb.scorpio.framework.job.registry.JobFeatureGate;
import com.lvpb.scorpio.framework.job.registry.JobHandlerRegistry;
import com.lvpb.scorpio.framework.job.schedule.JobScheduleService;
import com.lvpb.scorpio.framework.job.schedule.SchedulerManager;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import com.lvpb.scorpio.framework.job.store.memory.InMemoryJobConfigStore;
import com.lvpb.scorpio.framework.job.store.memory.InMemoryJobLogStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.quartz.Scheduler;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.quartz.autoconfigure.SchedulerFactoryBeanCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.Map;
import java.util.Objects;

/**
 * 任务调度（Quartz 薄壳）自动装配。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
@AutoConfiguration
@ConditionalOnProperty(prefix = JobConstants.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioJobProperties.class)
public class ScorpioJobAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioJobProperties properties;

    /**
     * @param applicationContext 上下文
     * @param properties         配置面
     */
    public ScorpioJobAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                        @NonNull ScorpioJobProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    /**
     * @param handlers 处理器
     * @return 目录（构造期填满）
     */
    @Bean
    @ConditionalOnMissingBean
    public JobHandlerRegistry jobHandlerRegistry(ListableBeanFactory beanFactory,
                                                 ObjectProvider<JobFeatureGate> featureGate) {
        return new JobHandlerRegistry(beanFactory, featureGate.getIfAvailable());
    }

    /**
     * @param scheduler       Quartz
     * @param handlerRegistry 目录
     * @return 薄壳
     */
    @Bean
    @ConditionalOnMissingBean
    public SchedulerManager schedulerManager(Scheduler scheduler, JobHandlerRegistry handlerRegistry) {
        return new SchedulerManager(scheduler, handlerRegistry);
    }

    /**
     * @param configStore      台账
     * @param logStore         日志
     * @param schedulerManager 薄壳
     * @param handlerRegistry  目录
     * @return 短注册 API
     */
    @Bean
    @ConditionalOnMissingBean
    public JobScheduleService jobScheduleService(JobConfigStore configStore, JobLogStore logStore,
                                                 SchedulerManager schedulerManager,
                                                 JobHandlerRegistry handlerRegistry) {
        return new JobScheduleService(configStore, logStore, schedulerManager, handlerRegistry, properties);
    }

    /**
     * SKIP_IF_RUNNING veto。
     *
     * @return 定制器
     */
    @Bean
    public SchedulerFactoryBeanCustomizer scorpioJobSkipListenerCustomizer() {
        return factory -> factory.setGlobalTriggerListeners(new JobSkipTriggerListener(applicationContext));
    }

    /**
     * @param channels 渠道
     * @return 分发器
     */
    @Bean
    @ConditionalOnMissingBean
    public JobAlarmDispatcher jobAlarmDispatcher(ObjectProvider<JobAlarmChannel> channels) {
        return new JobAlarmDispatcher(channels.orderedStream().toList());
    }

    /**
     * outbound 不在 classpath 时的拒发渠道。
     *
     * @return Webhook 渠道（无发送器）
     */
    @Bean
    @ConditionalOnMissingClass("com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient")
    @ConditionalOnMissingBean(WebhookJobAlarmChannel.class)
    public WebhookJobAlarmChannel webhookJobAlarmChannelFallback() {
        return new WebhookJobAlarmChannel(null);
    }

    /**
     * outbound 在 classpath 时：用 SecureOutboundClient(JOB_WEBHOOK) 发送。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Configuration
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient")
    static class OutboundWebhookConfiguration {

        /**
         * @param outboundClientProvider 受控出站
         * @return 覆盖 fallback 的 Webhook 渠道
         */
        @Bean
        @ConditionalOnMissingBean(WebhookJobAlarmChannel.class)
        WebhookJobAlarmChannel webhookJobAlarmChannel(
                ObjectProvider<com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient>
                        outboundClientProvider) {
            com.lvpb.scorpio.framework.outbound.client.SecureOutboundClient client =
                    outboundClientProvider.getIfAvailable();
            if (Objects.isNull(client)) {
                return new WebhookJobAlarmChannel(null);
            }
            return new WebhookJobAlarmChannel((url, body) -> client.execute(
                    new com.lvpb.scorpio.framework.outbound.model.OutboundRequest(
                            com.lvpb.scorpio.framework.outbound.scene.OutboundScene.JOB_WEBHOOK.scene(),
                            "POST",
                            url,
                            Map.of("Content-Type", "application/json; charset=UTF-8"),
                            body,
                            null)));
        }
    }

    /**
     * @param configStoreProvider 台账
     * @param schedulerManager    薄壳
     * @return 对账
     */
    @Bean
    @ConditionalOnMissingBean
    public JobReconciliationService jobReconciliationService(
            ObjectProvider<JobConfigStore> configStoreProvider, SchedulerManager schedulerManager) {
        return new JobReconciliationService(configStoreProvider.getIfAvailable(), schedulerManager, properties);
    }

    /**
     * @param configStoreProvider 配置
     * @param logStoreProvider    日志
     * @return 清理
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
     * @return 内存配置台账
     */
    @Bean
    @ConditionalOnMissingBean(JobConfigStore.class)
    public InMemoryJobConfigStore inMemoryJobConfigStore() {
        log.warn("[scorpio-job] 未发现业务 JobConfigStore，使用进程内配置台账（重启即丢）");
        return new InMemoryJobConfigStore();
    }

    /**
     * @return 内存日志台账
     */
    @Bean
    @ConditionalOnMissingBean(JobLogStore.class)
    public InMemoryJobLogStore inMemoryJobLogStore() {
        log.warn("[scorpio-job] 未发现业务 JobLogStore，使用进程内日志台账（重启即丢）");
        return new InMemoryJobLogStore();
    }

    /**
     * 全部单例就绪后执行启动检查。
     */
    @Override
    public void afterSingletonsInstantiated() {
        JobProfile profile = properties.resolvedProfile();
        if (profile == JobProfile.JDBC
                && Objects.isNull(applicationContext.getBeanProvider(javax.sql.DataSource.class).getIfAvailable())) {
            throw new FrameworkException(JobReason.JOB_DATASOURCE_REQUIRED);
        }
        JobConfigStore configStore = applicationContext.getBeanProvider(JobConfigStore.class).getIfAvailable();
        JobLogStore logStore = applicationContext.getBeanProvider(JobLogStore.class).getIfAvailable();
        if (Objects.isNull(configStore) || Objects.isNull(logStore)) {
            throw new FrameworkException(JobReason.JOB_STORE_REQUIRED);
        }
        int recovered = applicationContext.getBean(JobScheduleService.class).recoverHanging();
        applicationContext.getBean(JobReconciliationService.class).reconcile();
        registerCleanJobQuietly();

        JobHandlerRegistry registry = applicationContext.getBean(JobHandlerRegistry.class);
        log.info("[scorpio] job 已装配（profile={} | 处理器 {} | 悬挂恢复 {} | 留存 {} 天）",
                profile.name().toLowerCase(), registry.size(), recovered, properties.getLogRetentionDays());
    }

    private void registerCleanJobQuietly() {
        try {
            Scheduler scheduler = applicationContext.getBean(Scheduler.class);
            org.quartz.JobKey key = org.quartz.JobKey.jobKey("scorpio-log-clean", JobConstants.SYSTEM_GROUP);
            if (Objects.isNull(scheduler.getJobDetail(key))) {
                org.quartz.JobDetail detail = org.quartz.JobBuilder.newJob(JobLogCleanRunner.class)
                        .withIdentity(key)
                        .storeDurably()
                        .build();
                long intervalMillis = properties.getCleanupInterval().toMillis();
                org.quartz.Trigger trigger = org.quartz.TriggerBuilder.newTrigger()
                        .withIdentity("scorpio-log-clean-trigger", JobConstants.SYSTEM_GROUP)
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
     * 内置清理 Job。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    public static class JobLogCleanRunner implements org.quartz.Job {

        @Override
        public void execute(org.quartz.JobExecutionContext context) {
            try {
                Object ctx = context.getScheduler().getContext().get("applicationContext");
                if (ctx instanceof ApplicationContext applicationContext) {
                    applicationContext.getBean(JobLogCleanService.class).cleanRound();
                }
            } catch (Exception ignored) {
                // 下一轮
            }
        }
    }

    /**
     * plugin 在 classpath 时接入功能门禁。缺席则任务注册与执行与原来一致。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.plugin.feature.FeatureGateChecker")
    static class PluginFeatureConfiguration {

        /**
         * @param checking STARTUP 快照；plugin 未启用时没有
         * @param gates    原始门禁
         * @return 任务门禁
         */
        @Bean
        @ConditionalOnMissingBean(JobFeatureGate.class)
        public JobFeatureGate pluginJobFeatureGate(
                org.springframework.beans.factory.ObjectProvider<com.lvpb.scorpio.framework.plugin.feature.CheckingFeatureGate> checking,
                org.springframework.beans.factory.ObjectProvider<com.lvpb.scorpio.framework.plugin.feature.FeatureGate> gates) {
            return new PluginJobFeatureGate(checking, gates);
        }
    }
}
