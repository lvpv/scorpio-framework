package com.lvpb.scorpio.framework.mq.publish;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.mq.broadcast.EventBroadcaster;
import com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties;
import com.lvpb.scorpio.framework.mq.exception.MqReason;
import com.lvpb.scorpio.framework.mq.metrics.MqMetrics;
import com.lvpb.scorpio.framework.mq.outbox.OutboxRecord;
import com.lvpb.scorpio.framework.mq.outbox.OutboxStatus;
import com.lvpb.scorpio.framework.mq.outbox.OutboxStore;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * EventBus 的 Spring 实现。
 *
 * <p>publish 只在真实事务里注册 afterCommit；仅有同步器不算。嵌套 afterCommit
 * 用 ThreadLocal 直接发。local 档或没有 Store 时，可靠三方法抛
 * 10000005001 且不写账。广播关闭时拒绝；已打开但 Redis 缺席或 publish 抛错时，
 * 本机恰好一次。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class SpringEventBus implements EventBus {

    /**
     * afterCommit 执行期守卫。回调里再 publish 时同步器列表已是快照，新注册的不会被调用。
     */
    private static final ThreadLocal<Boolean> IN_AFTER_COMMIT = new ThreadLocal<>();

    private final ApplicationEventPublisher eventPublisher;
    private final ObjectProvider<OutboxStore> storeProvider;
    private final ObjectProvider<EventBroadcaster> broadcasterProvider;
    private final EventTypeRegistry registry;
    private final ScorpioMqProperties properties;
    private final MqMetrics metrics;
    private final TransactionTemplate standaloneTransaction;
    private final AtomicLong broadcastFallbackCount = new AtomicLong();

    /**
     * @param eventPublisher      Spring 事件发布器
     * @param storeProvider       账本，可缺席
     * @param broadcasterProvider 广播器，可缺席
     * @param registry            事件注册表
     * @param properties          配置
     * @param transactionManager  事务管理器，可缺席
     * @param metrics             计数
     */
    public SpringEventBus(ApplicationEventPublisher eventPublisher,
                          ObjectProvider<OutboxStore> storeProvider,
                          ObjectProvider<EventBroadcaster> broadcasterProvider,
                          EventTypeRegistry registry,
                          ScorpioMqProperties properties,
                          @Nullable PlatformTransactionManager transactionManager,
                          MqMetrics metrics) {
        this.eventPublisher = eventPublisher;
        this.storeProvider = storeProvider;
        this.broadcasterProvider = broadcasterProvider;
        this.registry = registry;
        this.properties = properties;
        this.metrics = Objects.isNull(metrics) ? MqMetrics.NOOP : metrics;
        TransactionTemplate template = Objects.nonNull(transactionManager)
                ? new TransactionTemplate(transactionManager) : null;
        if (Objects.nonNull(template)) {
            template.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
        }
        this.standaloneTransaction = template;
    }

    /**
     * 广播改走本机的次数。测试读取。
     *
     * @return 累计次数
     */
    public long broadcastFallbackCount() {
        return broadcastFallbackCount.get();
    }

    /**
     * 发布领域事件。
     *
     * @param event 事件
     */
    @Override
    public void publish(DomainEvent event) {
        afterCommitOrNow(() -> eventPublisher.publishEvent(event));
    }

    /**
     * 向全部实例广播领域事件。
     *
     * @param event 事件
     */
    @Override
    public void publishBroadcast(DomainEvent event) {
        if (!properties.getBroadcast().isEnabled()) {
            throw new FrameworkException(MqReason.EVENT_BROADCAST_DISABLED);
        }
        EventPayloadCodec.requireEventType(event);
        requireRegistered(event);
        String payload = EventPayloadCodec.serialize(event);
        afterCommitOrNow(() -> deliverBroadcast(event, payload));
    }

    /**
     * 把领域事件写入 Outbox，待提交后投递。
     *
     * @param event 事件
     */
    @Override
    public void publishReliable(DomainEvent event) {
        enqueue(requireStore(), event, LocalDateTime.now());
    }

    /**
     * 把领域事件推迟到指定时间后再投递。
     *
     * @param event 事件
     * @param delay 延迟
     */
    @Override
    public void publishDelayed(DomainEvent event, Duration delay) {
        OutboxStore store = requireStore();
        if (Objects.isNull(delay) || delay.isNegative() || delay.isZero()) {
            throw new FrameworkException(MqReason.EVENT_DELAY_INVALID);
        }
        enqueue(store, event, LocalDateTime.now().plus(delay));
    }

    /**
     * 批量写入 Outbox。
     *
     * @param events 事件列表
     */
    @Override
    public void publishBatch(List<? extends DomainEvent> events) {
        OutboxStore store = requireStore();
        if ((Objects.isNull(events) || events.isEmpty())) {
            return;
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            writeOutbox(store, events.stream().map(event -> buildRecord(store, event, LocalDateTime.now())).toList());
        } else {
            TransactionTemplate template = standaloneTransaction;
            if (Objects.isNull(template)) {
                writeOutbox(store, events.stream().map(event -> buildRecord(store, event, LocalDateTime.now())).toList());
            } else {
                template.executeWithoutResult(status -> writeOutbox(store,
                        events.stream().map(event -> buildRecord(store, event, LocalDateTime.now())).toList()));
            }
        }
        log.info("[scorpio][mq] 批量可靠事件已落账（{} 条）", events.size());
    }

    private void deliverBroadcast(DomainEvent event, String payload) {
        EventBroadcaster broadcaster = broadcasterProvider.getIfAvailable();
        if (Objects.isNull(broadcaster)) {
            log.warn("[scorpio][mq] 广播底座缺席，本机一次（{}）", EventPayloadCodec.observeLine(event));
            publishLocalFallback(event);
            return;
        }
        try {
            broadcaster.broadcast(event, event.getEventType(), payload);
        } catch (RuntimeException ex) {
            log.warn("[scorpio][mq] 广播发布失败，本机一次（{}）: {}", EventPayloadCodec.observeLine(event), ex.getMessage());
            publishLocalFallback(event);
        }
    }

    private void publishLocalFallback(DomainEvent event) {
        eventPublisher.publishEvent(event);
        broadcastFallbackCount.incrementAndGet();
        metrics.increment("mq.broadcast.fallback");
    }

    private void enqueue(OutboxStore store, DomainEvent event, LocalDateTime availableAt) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            writeOutbox(store, List.of(buildRecord(store, event, availableAt)));
            return;
        }
        if (Objects.isNull(standaloneTransaction)) {
            writeOutbox(store, List.of(buildRecord(store, event, availableAt)));
            return;
        }
        standaloneTransaction.executeWithoutResult(status ->
                writeOutbox(store, List.of(buildRecord(store, event, availableAt))));
    }

    /**
     * 组装账本。租户保持事件上的值，null 不改成平台租户。主键留给账本实现分配
     * （平台沿用已有 CosId / ASSIGN_ID），这里不另造一套号。
     */
    private OutboxRecord buildRecord(OutboxStore store, DomainEvent event, LocalDateTime availableAt) {
        EventPayloadCodec.requireEventType(event);
        requireRegistered(event);
        String payload = EventPayloadCodec.serialize(event);
        EventPayloadCodec.checkSize(payload, properties.getOutbox().getPayloadMaxBytes());

        OutboxRecord record = new OutboxRecord();
        Long tenantId = event.getTenantId();
        record.setTenantId(tenantId);
        record.setEventId(event.getEventId());
        record.setEventType(event.getEventType());
        record.setEventVersion(event.getEventVersion());
        record.setSource(event.getSource());
        record.setAggregateType(event.getAggregateType());
        record.setAggregateId(event.getAggregateId());
        if (Objects.nonNull(event.getAggregateType()) && Objects.nonNull(event.getAggregateId())) {
            record.setAggregateSequence(store.nextSequence(tenantId, event.getAggregateType(), event.getAggregateId()));
        }
        record.setPayload(payload);
        record.setChecksum(EventPayloadCodec.sha256(payload));
        record.setDeliveryStatus(OutboxStatus.PENDING);
        record.setRetryCount(0);
        record.setAvailableAt(availableAt);
        record.setTraceId(event.getTraceId());
        return record;
    }

    private void writeOutbox(OutboxStore store, List<OutboxRecord> records) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            store.insertBatch(records);
            return;
        }
        if (Objects.isNull(standaloneTransaction)) {
            store.insertBatch(records);
            return;
        }
        standaloneTransaction.executeWithoutResult(status -> store.insertBatch(records));
    }

    private void requireRegistered(DomainEvent event) {
        if (Objects.isNull(registry.resolve(event.getEventType()))) {
            throw new FrameworkException(MqReason.EVENT_TYPE_NOT_REGISTERED);
        }
    }

    /**
     * local 档或没有 Store 都拒绝，且调用方尚未写账。
     */
    private OutboxStore requireStore() {
        if (!properties.reliableEnabled()) {
            throw new BusinessException(CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED);
        }
        OutboxStore store = storeProvider.getIfAvailable();
        if (Objects.isNull(store)) {
            throw new BusinessException(CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED);
        }
        return store;
    }

    /**
     * 只有真实事务才注册 afterCommit。嵌套 afterCommit 直接执行。
     *
     * @param action 发布动作
     */
    private void afterCommitOrNow(Runnable action) {
        // 热路径 ThreadLocal：用 Boolean.TRUE.equals 读取，避免 == null
        if (Boolean.TRUE.equals(IN_AFTER_COMMIT.get())) {
            action.run();
            return;
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        IN_AFTER_COMMIT.set(Boolean.TRUE);
                        action.run();
                    } catch (Exception ex) {
                        log.error("[scorpio][mq] 提交后发布失败（事务已提交不回滚）: {}", ex.getMessage(), ex);
                    } finally {
                        IN_AFTER_COMMIT.remove();
                    }
                }
            });
            return;
        }
        action.run();
    }
}
