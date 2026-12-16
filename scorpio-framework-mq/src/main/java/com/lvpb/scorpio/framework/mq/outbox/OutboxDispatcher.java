package com.lvpb.scorpio.framework.mq.outbox;

import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventRegistry;
import com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties;
import com.lvpb.scorpio.framework.mq.metrics.MqMetrics;
import com.lvpb.scorpio.framework.mq.registry.EventContextRestorer;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import com.lvpb.scorpio.framework.mq.transport.EventTransport;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Outbox 调度器：认领、续租、本进程投递、状态标记。
 *
 * <p>主人是进程级 UUID。投递期间每 lease/3 续租；续租失败不调用监听器，
 * 已经在监听器里则结束后不标 DELIVERED。mark 返回 false 只记日志。
 * 上下文只包在通道的监听器里，mark* 之前清掉线程租户。</p>
 *
 * @author lvpb
 */
@Slf4j
public class OutboxDispatcher implements AutoCloseable {

    private final OutboxStore store;
    private final EventTransport transport;
    private final EventTypeRegistry registry;
    private final ScorpioMqProperties properties;
    private final MqMetrics metrics;
    private final String owner;

    private volatile @Nullable ScheduledExecutorService scheduler;
    private final AtomicBoolean started = new AtomicBoolean(false);
    private final Object lifecycleLock = new Object();
    private volatile boolean closed;

    /**
     * @param store      账本，启动防线保证可靠档非空
     * @param transport  投递通道，可靠档禁止远端时启动防线会先失败
     * @param registry   事件类型注册表
     * @param properties 配置
     * @param metrics    计数，没有 Micrometer 时为 NOOP
     */
    public OutboxDispatcher(@Nullable OutboxStore store, @Nullable EventTransport transport,
                            EventTypeRegistry registry, ScorpioMqProperties properties,
                            MqMetrics metrics) {
        this.store = store;
        this.transport = transport;
        this.registry = registry;
        this.properties = properties;
        this.metrics = metrics == null ? MqMetrics.NOOP : metrics;
        this.owner = "mq-" + UUID.randomUUID();
    }

    /**
     * 启动周期调度。重复调用无效果。
     */
    public void start() {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        long intervalMillis = properties.getOutbox().getDispatchInterval().toMillis();
        ScheduledExecutorService created = Executors.newSingleThreadScheduledExecutor(
                ThreadFactoryBuilder.create()
                        .setNamePrefix("scorpio-mq-dispatcher")
                        .setDaemon(true)
                        .build());
        created.scheduleWithFixedDelay(this::dispatchRound, intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
        synchronized (lifecycleLock) {
            if (closed) {
                created.shutdownNow();
                return;
            }
            this.scheduler = created;
        }
    }

    /**
     * 单轮调度。测试可直接调用。异常留在本轮，不取消后续周期。
     */
    void dispatchRound() {
        try {
            ScorpioMqProperties.Outbox outbox = properties.getOutbox();
            List<OutboxRecord> claimed = store.claimBatch(owner, outbox.getBatchSize(), outbox.getLeaseDuration());
            for (OutboxRecord record : claimed) {
                deliverOne(record);
            }
            cleanupQuietly(outbox.getRetention(), outbox.getCleanupBatch());
        } catch (Exception ex) {
            log.error("[scorpio][mq] 调度轮异常（下一轮继续）: {}", ex.getMessage(), ex);
        }
    }

    private void deliverOne(OutboxRecord record) {
        Duration lease = properties.getOutbox().getLeaseDuration();
        if (!store.renewLease(record.getId(), owner, lease)) {
            log.warn("[scorpio][mq] 续租失败，不调用监听器（eventId: {}）", record.getEventId());
            return;
        }
        DomainEvent event;
        try {
            event = openEvent(record);
        } catch (PoisonMessageException poison) {
            markPoison(record, poison);
            return;
        }
        AtomicBoolean lost = new AtomicBoolean(false);
        ScheduledExecutorService renewer = startRenewer(record.getId(), lease, lost);
        try {
            if (lost.get()) {
                log.warn("[scorpio][mq] 续租失败，不调用监听器（eventId: {}）", record.getEventId());
                return;
            }
            transport.deliver(event);
            EventContextRestorer.clear();
            if (lost.get() || !store.renewLease(record.getId(), owner, lease)) {
                log.warn("[scorpio][mq] 续租失败，不标记送达（eventId: {}）", record.getEventId());
                return;
            }
            if (!transport.completesOutboxOnReturn()) {
                log.error("[scorpio][mq] 通道写出成功不等于 Outbox 送达，等待对端 ack 回写同一行（eventId: {}）",
                        record.getEventId());
                return;
            }
            if (!store.markDelivered(record.getId(), owner)) {
                log.warn("[scorpio][mq] 标记送达未生效，租约已不属于本进程（eventId: {}）", record.getEventId());
                return;
            }
            metrics.increment("mq.outbox.delivered");
        } catch (Exception ex) {
            EventContextRestorer.clear();
            if (lost.get()) {
                log.warn("[scorpio][mq] 续租失败，不改写他人的行（eventId: {}）", record.getEventId());
                return;
            }
            markFailure(record, ex);
        } finally {
            renewer.shutdownNow();
            EventContextRestorer.clear();
        }
    }

    private DomainEvent openEvent(OutboxRecord record) {
        try {
            if (!Objects.equals(EventPayloadCodec.sha256(nullToEmpty(record.getPayload())), record.getChecksum())) {
                throw new PoisonMessageException("CHECKSUM_MISMATCH", new IllegalStateException("checksum"));
            }
            Class<? extends DomainEvent> type = registry.resolve(record.getEventType());
            if (ObjectUtil.isNull(type)) {
                throw new PoisonMessageException("UNKNOWN_EVENT_TYPE",
                        new IllegalStateException(String.valueOf(record.getEventType())));
            }
            DomainEvent event = EventPayloadCodec.deserialize(record.getPayload(), type);
            Integer declared = DomainEventRegistry.resolveEventVersion(type);
            if (!Objects.equals(record.getEventVersion(), event.getEventVersion())
                    || !Objects.equals(declared, event.getEventVersion())) {
                throw new PoisonMessageException("VERSION_INCOMPATIBLE", new IllegalStateException("version"));
            }
            return event;
        } catch (PoisonMessageException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new PoisonMessageException("POISON_" + ex.getClass().getSimpleName(), ex);
        }
    }

    private void markPoison(OutboxRecord record, PoisonMessageException poison) {
        int retryCount = ObjectUtil.defaultIfNull(record.getRetryCount(), 0);
        if (!store.markDead(record.getId(), owner, retryCount, poison.errorType())) {
            log.warn("[scorpio][mq] 毒消息未改写成死信，租约已不属于本进程（eventId: {}）", record.getEventId());
            return;
        }
        metrics.increment("mq.outbox.dead");
        log.error("[scorpio][mq] 毒消息直接死信（eventId: {} | eventType: {} | error: {}）",
                record.getEventId(), record.getEventType(), poison.errorType());
    }

    private void markFailure(OutboxRecord record, Exception ex) {
        Duration lease = properties.getOutbox().getLeaseDuration();
        if (!store.renewLease(record.getId(), owner, lease)) {
            log.warn("[scorpio][mq] 续租失败，不把行改成重试或死信（eventId: {}）", record.getEventId());
            return;
        }
        int retryCount = ObjectUtil.defaultIfNull(record.getRetryCount(), 0) + 1;
        String errorType = ex instanceof PoisonMessageException poison
                ? poison.errorType()
                : ex.getClass().getSimpleName();
        ScorpioMqProperties.Outbox outbox = properties.getOutbox();
        boolean dead = retryCount >= outbox.getMaxRetries() || ex instanceof PoisonMessageException;
        boolean marked = dead
                ? store.markDead(record.getId(), owner, retryCount, errorType)
                : store.markRetry(record.getId(), owner, retryCount,
                LocalDateTime.now().plus(backoffOf(retryCount, outbox.getBackoff())), errorType);
        if (!marked) {
            log.warn("[scorpio][mq] 失败状态未改写，租约已不属于本进程（eventId: {}）", record.getEventId());
            return;
        }
        if (dead) {
            metrics.increment("mq.outbox.dead");
            log.error("[scorpio][mq] 事件投递死信（eventId: {} | retry: {} | error: {}）",
                    record.getEventId(), retryCount, errorType);
            return;
        }
        metrics.increment("mq.outbox.retry");
        log.warn("[scorpio][mq] 事件投递失败待重试（eventId: {} | retry: {} | error: {}）",
                record.getEventId(), retryCount, errorType);
    }

    private ScheduledExecutorService startRenewer(Long id, Duration lease, AtomicBoolean lost) {
        long intervalMillis = Math.max(1L, lease.toMillis() / 3L);
        ScheduledExecutorService renewer = Executors.newSingleThreadScheduledExecutor(
                ThreadFactoryBuilder.create().setNamePrefix("scorpio-mq-lease-").setDaemon(true).build());
        renewer.scheduleWithFixedDelay(() -> {
            try {
                if (!store.renewLease(id, owner, lease)) {
                    lost.set(true);
                }
            } catch (Exception ex) {
                lost.set(true);
                log.warn("[scorpio][mq] 续租异常（eventId 行 {}）: {}", id, ex.getMessage());
            }
        }, intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
        return renewer;
    }

    private Duration backoffOf(int retryCount, List<Duration> backoff) {
        if (ObjectUtil.isEmpty(backoff)) {
            return Duration.ofSeconds(5);
        }
        int index = Math.min(Math.max(retryCount - 1, 0), backoff.size() - 1);
        return backoff.get(index);
    }

    private void cleanupQuietly(Duration retention, int batch) {
        try {
            int cleaned = store.cleanupDelivered(LocalDateTime.now().minus(retention), batch);
            if (cleaned > 0) {
                log.info("[scorpio][mq] 保留期清理 {} 条已送达记录", cleaned);
            }
        } catch (Exception ex) {
            log.warn("[scorpio][mq] 保留期清理失败（下一轮重试）: {}", ex.getMessage());
        }
    }

    private static String nullToEmpty(@Nullable String payload) {
        return payload == null ? "" : payload;
    }

    @Override
    public void close() {
        synchronized (lifecycleLock) {
            closed = true;
            ScheduledExecutorService current = scheduler;
            scheduler = null;
            if (ObjectUtil.isNotNull(current)) {
                current.shutdownNow();
            }
        }
    }

    /**
     * 不可重试的毒消息。
     */
    static final class PoisonMessageException extends RuntimeException {

        private final String errorType;

        private PoisonMessageException(String errorType, Throwable cause) {
            super(errorType, cause);
            this.errorType = errorType;
        }

        private String errorType() {
            return errorType;
        }
    }
}
