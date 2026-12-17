package com.lvpb.scorpio.framework.log.config;

import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.log.aspect.LogRequestSupport;
import com.lvpb.scorpio.framework.log.aspect.OperationLogAspect;
import com.lvpb.scorpio.framework.log.context.AuditSnapshots;
import com.lvpb.scorpio.framework.log.delivery.AsyncBatchDelivery;
import com.lvpb.scorpio.framework.log.delivery.LogDelivery;
import com.lvpb.scorpio.framework.log.delivery.LogDeliveryRouter;
import com.lvpb.scorpio.framework.log.delivery.ReliableDelivery;
import com.lvpb.scorpio.framework.log.delivery.SyncDelivery;
import com.lvpb.scorpio.framework.log.listener.AuthEventListener;
import com.lvpb.scorpio.framework.log.listener.LogStoreEventListener;
import com.lvpb.scorpio.framework.log.mask.LogMasker;
import com.lvpb.scorpio.framework.log.service.LogService;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * log 模块自动装配（39 号 Q7——Store 缺席防线+三段条件装配+自知五维）。
 *
 * <p><b>模块总开关</b>（P0-2 修复补齐）：类级 scorpio.log.enabled 缺省 true
 * ——与三段子开关（operation/login/security）形成两层结构，模块级 opt-out
 * 可达（能力按独立开关分档宪法）。</p>
 *
 * <p><b>Store 缺席防线</b>（S-Degrade / FD-1）：核心件仍
 * {@code @ConditionalOnBean(LogStore)}；无业务 Store 时由
 * {@link Slf4jLogStoreAutoConfiguration} 先装 {@code Slf4jLogStore}
 * （结构化日志降级 + WARN，不落库、不炸启动）。业务/system 官方
 * MyBatis Store 用 {@code @ConditionalOnMissingBean} 覆盖降级实现。</p>
 *
 * <p><b>三段条件装配</b>：切面随 operation.enabled / 监听器随 login.enabled
 * + auth 在场（@ConditionalOnClass）/ LogService 随 security.enabled——
 * 开关是启动期装配决策（改配置需重启），缺省全开零负担起步。</p>
 *
 * <p><b>RELIABLE 装配</b>：只有 mq 可靠档打开（{@code scorpio.mq.profile=reliable}）
 * 才登记 ReliableDelivery。mq 缺省 local 时，日志 RELIABLE 降级 ASYNC，
 * 避免每次操作日志把业务请求打成 10000005001。</p>
 *
 * @author lvpb
 */
@Slf4j
@AutoConfiguration(afterName = {
        "com.lvpb.scorpio.framework.mq.config.ScorpioMqAutoConfiguration",
        "com.lvpb.scorpio.framework.crypto.config.ScorpioCryptoAutoConfiguration"
})
@ConditionalOnProperty(prefix = "scorpio.log", name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioLogProperties.class)
public class ScorpioLogAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioLogProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文（自知面读取 Bean 在场态）
     * @param properties         配置面
     */
    public ScorpioLogAutoConfiguration(ApplicationContext applicationContext,
                                       ScorpioLogProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    // ==================== 投递器（Store 在场即装） ====================

    /**
     * 同步投递器（SYNC——业务线程直写）。
     *
     * @param store 存储实现
     * @return 投递器
     */
    @Bean
    @ConditionalOnBean(LogStore.class)
    @ConditionalOnMissingBean(SyncDelivery.class)
    public SyncDelivery syncDelivery(LogStore store) {
        return new SyncDelivery(store);
    }

    /**
     * 异步批量投递器（ASYNC 缺省档——有界队列+批量+满降级同步）。
     *
     * @param store      存储实现
     * @param properties 配置面（async 段）
     * @return 投递器
     */
    @Bean
    @ConditionalOnBean(LogStore.class)
    @ConditionalOnMissingBean(AsyncBatchDelivery.class)
    public AsyncBatchDelivery asyncBatchDelivery(LogStore store, ScorpioLogProperties properties) {
        return new AsyncBatchDelivery(store, properties);
    }

    // ==================== 业务辅助 ====================

    /**
     * 变更前后快照写入 {@link com.lvpb.scorpio.framework.log.context.AuditContext}
     * （配合 {@code @OperationLog(recordDiff=true)}；不依赖 LogStore）。
     *
     * @param properties 配置面（脱敏规则）
     * @return 快照助手
     */
    @Bean
    @ConditionalOnMissingBean(AuditSnapshots.class)
    public AuditSnapshots auditSnapshots(ScorpioLogProperties properties) {
        return new AuditSnapshots(properties);
    }

    // ==================== 路由与消费面 ====================

    /**
     * 投递路由器（DEFAULT 解析+目标缺席降级——切面/监听器/LogService 共用）。
     *
     * @param properties  配置面
     * @param deliveries  在场投递器列表（Spring 自动收集）
     * @return 路由器
     */
    @Bean
    @ConditionalOnBean(LogStore.class)
    @ConditionalOnMissingBean(LogDeliveryRouter.class)
    public LogDeliveryRouter logDeliveryRouter(ScorpioLogProperties properties,
                                               List<LogDelivery> deliveries) {
        return new LogDeliveryRouter(properties, deliveries);
    }

    /**
     * 无 Servlet 时的请求采集占位。
     */
    @Bean
    @ConditionalOnMissingClass("jakarta.servlet.http.HttpServletRequest")
    @ConditionalOnMissingBean(LogRequestSupport.class)
    public LogRequestSupport noopLogRequestSupport() {
        return LogRequestSupport.NOOP;
    }

    /**
     * 操作日志切面（@OperationLog——operation.enabled 控制，缺省 true）。
     */
    @Bean
    @ConditionalOnBean(LogStore.class)
    @ConditionalOnProperty(prefix = "scorpio.log.operation", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(OperationLogAspect.class)
    public OperationLogAspect operationLogAspect(ScorpioLogProperties properties,
                                                 LogDeliveryRouter router,
                                                 LogRequestSupport requestSupport,
                                                 org.springframework.beans.factory.ObjectProvider<org.springframework.transaction.PlatformTransactionManager> transactionManagerProvider) {
        return new OperationLogAspect(properties, router, requestSupport,
                transactionManagerProvider.getIfAvailable());
    }

    /**
     * 登录日志监听器（auth 四事件——auth 在场 + login.enabled）。
     *
     * <p>{@code @ConditionalOnClass} 按类名判断，避免 log 硬依赖 auth 类加载。</p>
     */
    @Bean
    @ConditionalOnBean(LogStore.class)
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.auth.event.AuthLoginSuccessEvent")
    @ConditionalOnProperty(prefix = "scorpio.log.login", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(AuthEventListener.class)
    public AuthEventListener authEventListener(ScorpioLogProperties properties, LogDeliveryRouter router) {
        return new AuthEventListener(properties, router);
    }

    /**
     * RELIABLE Outbox 投递后的落库消费者（缺则事件标 DELIVERED 但不进业务表）。
     */
    @Bean
    @ConditionalOnBean(LogStore.class)
    @ConditionalOnMissingBean(LogStoreEventListener.class)
    public LogStoreEventListener logStoreEventListener(LogStore store) {
        return new LogStoreEventListener(store);
    }

    /**
     * 日志编程式服务（安全日志首期写入面——security.enabled 控制）。
     *
     * @param properties 配置面
     * @param router     投递路由器
     * @return 服务
     */
    @Bean
    @ConditionalOnBean(LogStore.class)
    @ConditionalOnProperty(prefix = "scorpio.log.security", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    @ConditionalOnMissingBean(LogService.class)
    public LogService logService(ScorpioLogProperties properties, LogDeliveryRouter router,
                                 LogRequestSupport requestSupport) {
        return new LogService(properties, router, requestSupport);
    }

    // ==================== 自知（五维） ====================

    /**
     * 自知五维（装配收口）：三段开关/Store 形态/投递形态/队列参数/脱敏状态。
     */
    @Override
    public void afterSingletonsInstantiated() {
        LogStore store = applicationContext.getBeanProvider(LogStore.class).getIfAvailable();
        if (store == null) {
            log.warn("[scorpio][log] LogStore SPI 缺席——日志核心件未装配（@OperationLog 注解/登录监听/"
                    + "recordSecurity 均静默跳过）；请实现 LogStore SPI 或引入 system 层官方实现");
            return;
        }
        boolean reliableBean =
                applicationContext.getBeanProvider(ReliableDelivery.class).getIfAvailable() != null
                        || applicationContext.containsBean("scorpioLogReliableDeliveryRegistered");
        boolean operationEnabled = properties.getOperation().isEnabled();
        boolean loginEnabled = properties.getLogin().isEnabled();
        boolean securityEnabled = properties.getSecurity().isEnabled();
        log.info("[scorpio][log] 装配完成——Store: {} | 三段开关: operation={} login={} security={} | "
                        + "投递形态: SYNC+ASYNC 恒在, RELIABLE {}（缺席时 RELIABLE 路由降级 ASYNC） | "
                        + "队列: 容量 {} 批量 {} 间隔 {}ms | 脱敏: {} | crypto DesensitizeService: {}",
                store.getClass().getSimpleName(),
                operationEnabled, loginEnabled, securityEnabled,
                reliableBean ? "在场（Outbox 可靠）" : "未开（profile=local 时降级 ASYNC）",
                properties.getAsync().getQueueCapacity(),
                properties.getAsync().getBatchSize(),
                properties.getAsync().getFlushInterval().toMillis(),
                properties.getMask().isEnabled() ? "开（@LogMask + 字段名约定）" : "关（仅黑名单单层）",
                LogMasker.isDesensitizeBound() ? "已绑定" : "缺席（部分脱敏降级 ***）");
    }

    /**
     * Servlet 在场时的请求采集。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "jakarta.servlet.http.HttpServletRequest")
    static class ServletLogRequestConfiguration {

        @Bean
        @ConditionalOnMissingBean(LogRequestSupport.class)
        public LogRequestSupport servletLogRequestSupport() {
            return new com.lvpb.scorpio.framework.log.web.ServletLogRequestSupport();
        }
    }

    /**
     * crypto 在场时绑定脱敏函数。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService.class)
    static class CryptoDesensitizeBridgeConfiguration {

        @Bean
        public SmartInitializingSingleton scorpioLogCryptoDesensitizeBinder(
                ObjectProvider<com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService> desensitizeServices) {
            return () -> {
                com.lvpb.scorpio.framework.crypto.desensitize.DesensitizeService service =
                        desensitizeServices.getIfAvailable();
                LogMasker.bindDesensitize(service == null ? null : service::desensitize);
            };
        }
    }

    /**
     * mq 可靠档打开时，给日志路由补挂 RELIABLE 投递。
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties.class)
    @ConditionalOnBean({LogStore.class, EventBus.class, LogDeliveryRouter.class})
    static class MqReliableLogDeliveryConfiguration {

        @Bean
        public SmartInitializingSingleton scorpioLogReliableDeliveryRegistrar(
                com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties mqProperties,
                ObjectProvider<EventBus> eventBuses,
                ObjectProvider<LogDeliveryRouter> routers,
                ObjectProvider<ReliableDelivery> existing) {
            return () -> {
                if (!mqProperties.reliableEnabled() || existing.getIfAvailable() != null) {
                    return;
                }
                EventBus eventBus = eventBuses.getIfAvailable();
                LogDeliveryRouter router = routers.getIfAvailable();
                if (eventBus == null || router == null) {
                    return;
                }
                router.register(new ReliableDelivery(eventBus));
            };
        }

        @Bean(name = "scorpioLogReliableDeliveryRegistered")
        @ConditionalOnProperty(prefix = "scorpio.mq", name = "profile", havingValue = "reliable")
        public Object scorpioLogReliableDeliveryRegistered() {
            return Boolean.TRUE;
        }
    }
}
