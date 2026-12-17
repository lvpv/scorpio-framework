package com.lvpb.scorpio.framework.mq.config;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.mq.broadcast.EventBroadcaster;
import com.lvpb.scorpio.framework.mq.constant.MqConstants;
import com.lvpb.scorpio.framework.mq.exception.MqReason;
import com.lvpb.scorpio.framework.mq.metrics.MqMetrics;
import com.lvpb.scorpio.framework.mq.outbox.OutboxDispatcher;
import com.lvpb.scorpio.framework.mq.outbox.OutboxStore;
import com.lvpb.scorpio.framework.mq.publish.SpringEventBus;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeContributor;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import com.lvpb.scorpio.framework.mq.transport.EventTransport;
import com.lvpb.scorpio.framework.mq.transport.LocalEventTransport;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Conditional;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.StringUtils;

import java.lang.reflect.Modifier;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 消息总线与可靠投递（Outbox）自动装配。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
@AutoConfiguration(afterName = "org.redisson.spring.starter.RedissonAutoConfigurationV4")
@ConditionalOnProperty(prefix = MqConstants.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(ScorpioMqProperties.class)
public class ScorpioMqAutoConfiguration implements SmartInitializingSingleton {

    private final ApplicationContext applicationContext;
    private final ScorpioMqProperties properties;

    /**
     * 构造注入。
     *
     * @param applicationContext 应用上下文
     * @param properties           配置面
     */
    public ScorpioMqAutoConfiguration(@NonNull ApplicationContext applicationContext,
                                       @NonNull ScorpioMqProperties properties) {
        this.applicationContext = applicationContext;
        this.properties = properties;
    }

    // ==================== 注册表（三态扫描） ====================

    /**
     * 事件类型注册表（装配期一次性构建——带码注册+查重+序列化预检/无码跳过）。
     *
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean
    public EventTypeRegistry eventTypeRegistry(ObjectProvider<EventTypeContributor> contributors) {
        Map<String, Class<? extends DomainEvent>> mapping = new LinkedHashMap<>();
        contributors.orderedStream().forEach(contributor -> registerTypes(mapping, contributor.contribute()));
        registerTypes(mapping, scanEventTypes(properties.getEventPackages()));
        mapping.values().forEach(this::validateSerializable);
        return new EventTypeRegistry(mapping);
    }

    /**
     * EventBus 实现（core 冻结 5 方法的唯一实现 Bean——业务覆盖即换实现面）。
     *
     * @param eventPublisher      Spring 事件发布器
     * @param storeProvider       Outbox Store Provider（可空）
     * @param broadcasterProvider 广播器 Provider（可空）
     * @param registry            事件类型注册表
     * @param transactionManager  事务管理器 Provider（可空——无事务设施部署）
     * @return EventBus
     */
    @Bean
    @ConditionalOnMissingBean(EventBus.class)
    public EventBus eventBus(org.springframework.context.ApplicationEventPublisher eventPublisher,
                              ObjectProvider<OutboxStore> storeProvider,
                              ObjectProvider<EventBroadcaster> broadcasterProvider,
                              EventTypeRegistry registry,
                              ObjectProvider<PlatformTransactionManager> transactionManager,
                              ObjectProvider<MqMetrics> metricsProvider) {
        return new SpringEventBus(eventPublisher, storeProvider, broadcasterProvider,
                registry, properties, transactionManager.getIfAvailable(),
                metricsProvider.getIfAvailable(() -> MqMetrics.NOOP));
    }

    // ==================== Local Transport（缺省） ====================

    /**
     * 本实例通道（transport=local 缺省——谁认领谁消费）。
     *
     * @param eventPublisher Spring 事件发布器
     * @return Transport
     */
    @Bean
    @ConditionalOnMissingBean(EventTransport.class)
    @ConditionalOnProperty(prefix = MqConstants.CONFIG_PREFIX, name = "transport",
            havingValue = "local", matchIfMissing = true)
    public EventTransport localEventTransport(org.springframework.context.ApplicationEventPublisher eventPublisher) {
        return new LocalEventTransport(eventPublisher);
    }

    /**
     * Outbox 调度器（profile=reliable 才装配——启动在 afterSingletons）。
     *
     * <p>账本用 {@code ObjectProvider} 解析。缺席时调度器仍能创建，
     * 启动检查以 {@code EVENT_OUTBOX_STORE_REQUIRED} 失败，避免在创建单例时被缺 Bean 异常提前打断。</p>
     *
     * @param storeProvider     账本，可缺席
     * @param transportProvider 投递通道（可靠档禁止远端时故意缺席，由启动防线报错）
     * @param registry          注册表
     * @return 调度器
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    @Conditional(ReliableProfileCondition.class)
    public OutboxDispatcher outboxDispatcher(ObjectProvider<OutboxStore> storeProvider,
                                              ObjectProvider<EventTransport> transportProvider,
                                              EventTypeRegistry registry,
                                              ObjectProvider<MqMetrics> metricsProvider) {
        return new OutboxDispatcher(storeProvider.getIfAvailable(), transportProvider.getIfAvailable(),
                registry, properties, metricsProvider.getIfAvailable(() -> MqMetrics.NOOP));
    }

    // ==================== 启动防线与自知 ====================

    /**
     * 启动收口：调度器启动 + 双防线校验 + 自知日志。
     */
    @Override
    public void afterSingletonsInstantiated() {
        boolean reliable = properties.reliableEnabled();
        if (reliable && properties.getTransport() != ScorpioMqProperties.TransportMode.LOCAL) {
            throw new FrameworkException(MqReason.EVENT_RELIABLE_REMOTE_ACK_REQUIRED);
        }
        Object transport = applicationContext.getBeanProvider(EventTransport.class).getIfAvailable();
        if (properties.getTransport() != ScorpioMqProperties.TransportMode.LOCAL && Objects.isNull(transport)) {
            throw new FrameworkException(MqReason.EVENT_TRANSPORT_UNAVAILABLE);
        }
        Object store = applicationContext.getBeanProvider(OutboxStore.class).getIfAvailable();
        if (reliable) {
            if (Objects.isNull(store)) {
                throw new FrameworkException(MqReason.EVENT_OUTBOX_STORE_REQUIRED);
            }
            if (Objects.isNull(transport)) {
                throw new FrameworkException(MqReason.EVENT_TRANSPORT_UNAVAILABLE);
            }
            applicationContext.getBean(OutboxDispatcher.class).start();
        }
        EventTypeRegistry registry = applicationContext.getBean(EventTypeRegistry.class);
        Object broadcaster = applicationContext.getBeanProvider(EventBroadcaster.class).getIfAvailable();
        log.info("[scorpio] mq 已装配（profile: {} | Transport: {} | Store: {} | 广播: {} | 注册事件: {} 个 | "
                        + "调度: {}s×{} 批 / 租约 {}s / 重试 {} 次 / 保留 {}）",
                reliable ? "reliable" : "local",
                Objects.isNull(transport) ? "不可用" : transport.getClass().getSimpleName(),
                Objects.isNull(store) ? "缺席" : store.getClass().getSimpleName(),
                Objects.isNull(broadcaster) ? "关闭" : "RTopic",
                registry.size(),
                properties.getOutbox().getDispatchInterval().toSeconds(),
                properties.getOutbox().getBatchSize(),
                properties.getOutbox().getLeaseDuration().toSeconds(),
                properties.getOutbox().getMaxRetries(),
                properties.getOutbox().getRetention());
    }

    /**
     * 空包不扫描。无类型码的类留给 LOCAL，不进入注册表。
     *
     * @param packages 显式包
     * @return 具体事件类
     */
    private Collection<Class<? extends DomainEvent>> scanEventTypes(List<String> packages) {
        if ((Objects.isNull(packages) || packages.isEmpty())) {
            return List.of();
        }
        List<Class<? extends DomainEvent>> found = new ArrayList<>();
        for (String packageName : packages) {
            org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider scanner =
                    new org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider(false);
            scanner.addIncludeFilter(new org.springframework.core.type.filter.AssignableTypeFilter(DomainEvent.class));
            for (org.springframework.beans.factory.config.BeanDefinition bd : scanner.findCandidateComponents(packageName)) {
                try {
                    Class<?> type = Class.forName(bd.getBeanClassName());
                    if (type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
                        continue;
                    }
                    @SuppressWarnings("unchecked")
                    Class<? extends DomainEvent> eventType = (Class<? extends DomainEvent>) type;
                    found.add(eventType);
                } catch (ClassNotFoundException ignored) {
                }
            }
        }
        return found;
    }

    private void registerTypes(Map<String, Class<? extends DomainEvent>> mapping,
                               Collection<Class<? extends DomainEvent>> types) {
        if ((Objects.isNull(types) || types.isEmpty())) {
            return;
        }
        for (Class<? extends DomainEvent> eventType : types) {
            DomainEventType annotation = eventType.getAnnotation(DomainEventType.class);
            if (Objects.isNull(annotation) || (!StringUtils.hasText(annotation.value()))) {
                log.info("[scorpio][mq] 事件类无 @DomainEventType 跳过注册（仅 LOCAL 可用）: {}",
                        eventType.getName());
                continue;
            }
            Class<? extends DomainEvent> previous = mapping.putIfAbsent(annotation.value(), eventType);
            if (Objects.nonNull(previous) && previous != eventType) {
                throw new FrameworkException(MqReason.EVENT_TYPE_DUPLICATE);
            }
        }
    }

    /**
     * 启动预检比较身份字段，而不只是不抛异常。
     */
    private void validateSerializable(Class<? extends DomainEvent> eventType) {
        try {
            DomainEvent original = instantiate(eventType);
            DomainEvent restored = EventPayloadCodec.deserialize(EventPayloadCodec.serialize(original), eventType);
            assertSameIdentity(original, restored, eventType.getName());
        } catch (ReflectiveOperationException ex) {
            tryDeserializeProbe(eventType);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("事件类序列化预检失败: " + eventType.getName()
                    + " -> " + ex.getMessage(), ex);
        }
    }

    private void tryDeserializeProbe(Class<? extends DomainEvent> eventType) {
        String probe = "{\"eventId\":\"probe-id\",\"tenantId\":null,\"userId\":9,\"traceId\":\"probe-trace\","
                + "\"timestamp\":\"2026-01-01T00:00:00\",\"eventType\":\"probe\",\"eventVersion\":1}";
        try {
            DomainEvent restored = EventPayloadCodec.deserialize(probe, eventType);
            if (!"probe-id".equals(restored.getEventId())
                    || Objects.nonNull(restored.getTenantId())
                    || !Long.valueOf(9L).equals(restored.getUserId())
                    || !"probe-trace".equals(restored.getTraceId())
                    || !LocalDateTime.parse("2026-01-01T00:00:00").equals(restored.getTimestamp())
                    || !"probe".equals(restored.getEventType())
                    || !Integer.valueOf(1).equals(restored.getEventVersion())) {
                throw new IllegalStateException("探针身份与反序列化结果不一致");
            }
        } catch (RuntimeException ex) {
            throw new IllegalStateException("事件类反序列化预检失败: " + eventType.getName()
                    + " -> " + ex.getMessage(), ex);
        }
    }

    private void assertSameIdentity(DomainEvent expected, DomainEvent actual, String name) {
        if (!Objects.equals(expected.getEventId(), actual.getEventId())
                || !Objects.equals(expected.getTenantId(), actual.getTenantId())
                || !Objects.equals(expected.getUserId(), actual.getUserId())
                || !Objects.equals(expected.getTraceId(), actual.getTraceId())
                || !Objects.equals(expected.getTimestamp(), actual.getTimestamp())
                || !Objects.equals(expected.getEventType(), actual.getEventType())
                || !Objects.equals(expected.getEventVersion(), actual.getEventVersion())) {
            throw new IllegalStateException("事件身份往返不一致: " + name);
        }
    }

    private DomainEvent instantiate(Class<? extends DomainEvent> eventType) throws ReflectiveOperationException {
        return eventType.getDeclaredConstructor().newInstance();
    }

    // ==================== 嵌套条件装配（三方隔离） ====================

    /**
     * Redisson 底座接线（广播 + Stream Transport——类在场才加载本嵌套类）。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Slf4j
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RedissonClient.class)
    static class RedissonWiringConfiguration {

        /**
         * RTopic 广播器。broadcast.enabled 缺省 false，未打开不装配。
         *
         * @param redissonProvider Redisson Provider（可空——Bean 缺席时广播降级）
         * @param eventPublisher   Spring 事件发布器
         * @param registry         注册表
         * @return 广播器
         */
        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean(EventBroadcaster.class)
        @ConditionalOnBean(RedissonClient.class)
        @ConditionalOnProperty(prefix = MqConstants.CONFIG_PREFIX + ".broadcast", name = "enabled",
                havingValue = "true")
        public EventBroadcaster redisEventBroadcaster(
                RedissonClient redisson,
                org.springframework.context.ApplicationEventPublisher eventPublisher,
                EventTypeRegistry registry) {
            return new com.lvpb.scorpio.framework.mq.broadcast.RedisEventBroadcaster(
                    redisson, eventPublisher, registry);
        }

        /**
         * Redis Stream 通道（transport=redis——跨实例消费组）。
         *
         * @param redissonProvider Redisson Provider
         * @param eventPublisher   Spring 事件发布器
         * @param registry         注册表
         * @return Transport
         */
        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean(EventTransport.class)
        @Conditional(RemoteTransportPermittedCondition.class)
        @ConditionalOnBean(RedissonClient.class)
        @ConditionalOnProperty(prefix = MqConstants.CONFIG_PREFIX, name = "transport", havingValue = "redis")
        public EventTransport redisStreamTransport(
                RedissonClient redisson,
                org.springframework.context.ApplicationEventPublisher eventPublisher,
                EventTypeRegistry registry,
                ScorpioMqProperties properties) {
            return new com.lvpb.scorpio.framework.mq.transport.RedisStreamTransport(
                    redisson, eventPublisher, registry,
                    properties.getQueue().getStreamMaxLen());
        }
    }

    /**
     * RocketMQ Transport 接线（rocketmq-client 在场才加载——queue.type=rocketmq）。
     *
     * <p>构造即 start（producer/consumer 双端）——失败异常抛出启动失败
     *（fail-fast：配置了 queue 却连不上 nameServer 必须当场暴露）。</p>
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @Slf4j
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.apache.rocketmq.client.producer.DefaultMQProducer")
    static class RocketMqConfiguration {

        /**
         * RocketMQ 通道（transport=queue 且 type=rocketmq 双条件命中）。
         *
         * @param eventPublisher Spring 事件发布器
         * @param registry       注册表
         * @return Transport
         * @throws org.apache.rocketmq.client.exception.MQClientException start 失败
         */
        @Bean(destroyMethod = "close")
        @ConditionalOnMissingBean(EventTransport.class)
        @Conditional(RemoteTransportPermittedCondition.class)
        @ConditionalOnProperty(prefix = MqConstants.CONFIG_PREFIX, name = "transport", havingValue = "queue")
        @ConditionalOnProperty(prefix = MqConstants.CONFIG_PREFIX + ".queue", name = "type",
                havingValue = "rocketmq", matchIfMissing = true)
        public EventTransport rocketMqTransport(
                org.springframework.context.ApplicationEventPublisher eventPublisher,
                EventTypeRegistry registry,
                ScorpioMqProperties mqProperties) throws org.apache.rocketmq.client.exception.MQClientException {
            return new com.lvpb.scorpio.framework.mq.transport.RocketMqTransport(
                    mqProperties, eventPublisher, registry);
        }
    }

    /**
     * plugin 在 classpath 时，按 {@code @RequiresFeature} 决定监听器是否留下。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "com.lvpb.scorpio.framework.plugin.feature.FeatureGateChecker")
    static class PluginFeatureConfiguration {

        /**
         * @param applicationContext 上下文
         * @return 订阅守卫
         */
        @Bean
        @ConditionalOnMissingBean(MqFeatureSubscriptionGuard.class)
        public MqFeatureSubscriptionGuard mqFeatureSubscriptionGuard(ApplicationContext applicationContext) {
            return new MqFeatureSubscriptionGuard(applicationContext);
        }
    }
}
