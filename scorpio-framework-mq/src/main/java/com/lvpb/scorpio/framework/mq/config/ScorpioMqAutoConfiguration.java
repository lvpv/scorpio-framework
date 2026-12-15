package com.lvpb.scorpio.framework.mq.config;

import cn.hutool.core.lang.ClassScanner;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.mq.broadcast.EventBroadcaster;
import com.lvpb.scorpio.framework.mq.constant.MqConstants;
import com.lvpb.scorpio.framework.mq.exception.MqReason;
import com.lvpb.scorpio.framework.mq.outbox.OutboxDispatcher;
import com.lvpb.scorpio.framework.mq.outbox.OutboxStore;
import com.lvpb.scorpio.framework.mq.publish.SpringEventBus;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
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
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;

import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * mq 模块自动装配（27 号规格——批 5 装配收口）
 *
 * <p><b>对外 SPI 清单</b>（§5.2 归属声明）：</p>
 * <ul>
 *   <li>{@code OutboxStore}（<b>纯 SPI</b>——B-5 删除官方 mybatis 实现，能力中心提供
 *       官方实现；业务可 Bean 覆盖换存储）</li>
 *   <li>{@code EventTransport}（<b>S-Default</b>——local 缺省/redis/rocketmq
 *       三实现按配置路由；业务 Bean 覆盖最高优先——rabbitmq/kafka 扩展姿势）</li>
 *   <li>{@code EventBroadcaster}（<b>S-Default</b>——Redisson 在场注册 RTopic
 *       广播；缺席无 Bean→EventBus 本地降级一发）</li>
 * </ul>
 *
 * <p><b>启动防线</b>（Q1 防线 1 + Transport 可用性）：outbox.enabled=true 且无
 * Store → 启动失败（含修复指引）；声明的 transport 不可用（依赖缺席）→ 启动失败。</p>
 *
 * <p><b>注册表三态扫描</b>（Q7 实现期修正）：event-packages 显式包扫描（全
 * classpath 扫描代价不可控不做缺省）——带类型码注册+查重+序列化预检；无注解
 * 跳过（仅 LOCAL 合法）；重复码启动失败。发布期注册校验早于投递期毒消息暴露。</p>
 *
 * <p><b>装配顺序</b>（backlog 清理实证修正）：{@code after = RedissonAutoConfigurationV4}——
 * SB4 注册面是 V4 版本分派装配类（裸类 RedissonAutoConfiguration 仅 SB2 形态注册，
 * 指向它=空靶无效）；嵌套配置的方法级 {@code @ConditionalOnBean(RedissonClient)} 依赖
 * V4 先处理完。after 的类字面量以字符串入注解字节码，cache/redisson 缺席部署安全
 * 跳过（官方 optional 模式）。</p>
 *
 * <p><b>外层类零 rocketmq 类字面量</b>（tenant 实测教训免疫）：三方实现全
 * 嵌套条件装配隔离（redisson 仅 after 声明与嵌套类引用——外层类体零调用）。</p>
 *
 * @author lvpb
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
    public EventTypeRegistry eventTypeRegistry() {
        return new EventTypeRegistry(scanEventTypes(properties.getEventPackages()));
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
                              ObjectProvider<PlatformTransactionManager> transactionManager) {
        return new SpringEventBus(eventPublisher, storeProvider, broadcasterProvider,
                registry, properties, transactionManager.getIfAvailable());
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
     * Outbox 调度器（outbox.enabled=true 才装配——启动在 afterSingletons）。
     *
     * <p><b>B-5 修正（store.mybatis 整删暴露的时序缺陷）</b>：参数经
     * {@code ObjectProvider} 弱引用解析——Store 缺席时 Bean 仍可创建（store=null，
     * 启动防线拦截前不触达），由 afterSingletonsInstantiated 的防线 1 以钉死码
     * {@code EVENT_OUTBOX_STORE_REQUIRED} 显式失败；强依赖会在单例实例化期以
     * Spring 原生 NoSuchBeanDefinitionException 先炸，防线语义被绕过。</p>
     *
     * @param storeProvider 账本 Provider（纯 SPI——能力中心提供，可空）
     * @param transport     投递通道
     * @param registry      注册表
     * @return 调度器
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = MqConstants.CONFIG_PREFIX + ".outbox", name = "enabled", havingValue = "true")
    public OutboxDispatcher outboxDispatcher(ObjectProvider<OutboxStore> storeProvider,
                                              EventTransport transport, EventTypeRegistry registry) {
        return new OutboxDispatcher(storeProvider.getIfAvailable(), transport, registry, properties);
    }

    // ==================== 启动防线与自知 ====================

    /**
     * 启动收口：调度器启动 + 双防线校验 + 自知日志。
     */
    @Override
    public void afterSingletonsInstantiated() {
        // 防线 1：声明要可靠却无账本（Q1——配置错误启动期暴露）
        if (properties.getOutbox().isEnabled()) {
            if (ObjectUtil.isNull(applicationContext.getBeanProvider(OutboxStore.class).getIfAvailable())) {
                throw new FrameworkException(MqReason.EVENT_OUTBOX_STORE_REQUIRED);
            }
            // transport 有效性（声明的通道必须可用——redis 无 Redisson/queue 无 client）
            if (ObjectUtil.isNull(applicationContext.getBeanProvider(EventTransport.class).getIfAvailable())) {
                throw new FrameworkException(MqReason.EVENT_TRANSPORT_UNAVAILABLE);
            }
            applicationContext.getBean(OutboxDispatcher.class).start();
        }
        EventTypeRegistry registry = applicationContext.getBean(EventTypeRegistry.class);
        Object transport = applicationContext.getBeanProvider(EventTransport.class).getIfAvailable();
        Object store = applicationContext.getBeanProvider(OutboxStore.class).getIfAvailable();
        Object broadcaster = applicationContext.getBeanProvider(EventBroadcaster.class).getIfAvailable();
        log.info("[scorpio] mq 已装配（Transport: {} | Store: {} | 广播: {} | 注册事件: {} 个 | "
                        + "Outbox: {} | 调度: {}s×{} 批 / 租约 {}s / 重试 {} 次 / 保留 {}）",
                ObjectUtil.isNull(transport) ? "不可用" : transport.getClass().getSimpleName(),
                ObjectUtil.isNull(store) ? "缺席（RELIABLE 拒绝）" : "在场（" + store.getClass().getSimpleName() + "）",
                ObjectUtil.isNull(broadcaster) ? "降级本地一发" : "RTopic 模式订阅",
                registry.size(),
                properties.getOutbox().isEnabled() ? "启用" : "关闭（未声明 opt-out）",
                properties.getOutbox().getDispatchInterval().toSeconds(),
                properties.getOutbox().getBatchSize(),
                properties.getOutbox().getLeaseDuration().toSeconds(),
                properties.getOutbox().getMaxRetries(),
                properties.getOutbox().getRetention());
    }

    // ==================== 三态扫描（Q7 实现期修正——自扫不复用 core scan） ====================

    /**
     * 事件类型三态扫描。
     *
     * <p>mq 自扫：无 {@code @DomainEventType} 合法跳过（仅 LOCAL）；core 已去掉 scan。
     * event-packages 未配置=注册表空。</p>
     *
     * @param packages 扫描包列表
     * @return 类型码 → 事件类
     */
    private Map<String, Class<? extends DomainEvent>> scanEventTypes(java.util.List<String> packages) {
        if (ObjectUtil.isEmpty(packages)) {
            return Map.of();
        }
        Map<String, Class<? extends DomainEvent>> mapping = new LinkedHashMap<>();
        Map<String, String> classNames = new HashMap<>();
        for (String packageName : packages) {
            Set<Class<?>> classes = ClassScanner.scanPackage(packageName,
                    type -> DomainEvent.class.isAssignableFrom(type)
                            && !type.isInterface()
                            && !Modifier.isAbstract(type.getModifiers()));
            for (Class<?> type : classes) {
                @SuppressWarnings("unchecked")
                Class<? extends DomainEvent> eventType = (Class<? extends DomainEvent>) type;
                DomainEventType annotation = eventType.getAnnotation(DomainEventType.class);
                if (ObjectUtil.isNull(annotation) || StrUtil.isBlank(annotation.value())) {
                    // 三态②：无类型码合法跳过（仅 LOCAL——发布 RELIABLE/BROADCAST 时运行期拒）
                    log.info("[scorpio][mq] 事件类无 @DomainEventType 跳过注册（仅 LOCAL 可用）: {}",
                            eventType.getName());
                    continue;
                }
                String previous = classNames.put(annotation.value(), eventType.getName());
                if (ObjectUtil.isNotNull(previous) && !StrUtil.equals(previous, eventType.getName())) {
                    // 三态③：重复码 fail-fast（反序列化必错乱）
                    throw new FrameworkException(MqReason.EVENT_TYPE_DUPLICATE);
                }
                // 三态①：序列化性预检（反序列化契约启动期暴露——无参构造）
                validateSerializable(eventType);
                mapping.put(annotation.value(), eventType);
            }
        }
        return mapping;
    }

    /**
     * 序列化性预检（Q7 三选一裁决——完整评审 P2 修正：原实现只认无参构造，
     * 对 @JsonCreator/record 形态事件类启动误杀）。
     *
     * <p>探测顺序：①无参构造直接实例化序列化（最常见契约）；②缺失时转
     * Jackson 实际试解路径——构造含框架核心字段的探针 payload 走真实反序列化，
     * @JsonCreator/record 形态以运行时真实验证替代构造器形态假设。</p>
     */
    private void validateSerializable(Class<? extends DomainEvent> eventType) {
        try {
            EventPayloadCodec.serialize(instantiate(eventType));
        } catch (ReflectiveOperationException e) {
            // 无参构造缺失（@JsonCreator/record 形态）——转真实试解路径
            tryDeserializeProbe(eventType);
        } catch (Exception e) {
            throw new IllegalStateException("事件类序列化预检失败（启动 fail-fast——投递期毒消息提前暴露）: "
                    + eventType.getName() + " -> " + e.getMessage(), e);
        }
    }

    /**
     * Jackson 实际试解（探针 payload 含框架核心字段——DomainEvent 抽象层的
     * eventId/timestamp 契约字段 + null 业务字段）。
     */
    private void tryDeserializeProbe(Class<? extends DomainEvent> eventType) {
        String probe = "{\"eventType\":\"probe\",\"eventId\":\"probe\",\"eventVersion\":1,"
                + "\"timestamp\":\"2026-01-01T00:00:00\"}";
        try {
            DomainEvent probeEvent = EventPayloadCodec.deserialize(probe, eventType);
            EventPayloadCodec.serialize(probeEvent);
        } catch (Exception e) {
            throw new IllegalStateException("事件类反序列化预检失败（启动 fail-fast——无参构造与 Jackson "
                    + "重建契约均不满足，Q7 三选一探测全失败）: " + eventType.getName() + " -> " + e.getMessage(), e);
        }
    }

    private DomainEvent instantiate(Class<? extends DomainEvent> eventType) throws Exception {
        return eventType.getDeclaredConstructor().newInstance();
    }

    // ==================== 嵌套条件装配（三方隔离） ====================

    /**
     * Redisson 底座接线（广播 + Stream Transport——类在场才加载本嵌套类）。
     */
    @Slf4j
    @org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RedissonClient.class)
    static class RedissonWiringConfiguration {

        /**
         * RTopic 广播器（broadcast.enabled 缺省 true）。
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
                havingValue = "true", matchIfMissing = true)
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
