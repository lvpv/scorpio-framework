package com.lvpb.scorpio.framework.mq.outbox;

import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import com.lvpb.scorpio.framework.mq.transport.EventTransport;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Outbox 调度器（27 号 Q4——后台投递员：认领→投递→状态机→清理）
 *
 * <p><b>形态</b>：单线程守护 ScheduledExecutorService（policy 定时校准先例——
 * dispatchInterval 固定间隔）。单线程够用的裁决：单实例吞吐 20/s（批 100×5s），
 * 更高吞吐多实例部署（SKIP LOCKED 天然分摊）。</p>
 *
 * <p><b>投递纪律</b>：</p>
 * <ul>
 *   <li>逐条独立 try-catch——一条失败不影响批（Q7）</li>
 *   <li>反序列化失败/类型未注册 = 毒消息 → <b>直接 DEAD 不重试</b>（Q8——
 *       重试一万次也不会成功）</li>
 *   <li>投递失败 → 退避表 [min(retryCount, 表尾)]；超 maxRetries → DEAD
 *       （阻塞同聚合——Store 认领 SQL 的 NOT EXISTS 兜）</li>
 *   <li>errorType 只存异常类名不存原文（35 号 §5.12）</li>
 *   <li>每轮附带小批清理（retention 自平衡——Q4）</li>
 * </ul>
 *
 * <p><b>上下文恢复</b>（Q7）：投递线程从事件字段重建 TenantContext/UserContext/
 * TraceContext（事件即发布时刻快照——持久化字段是唯一可信源，不用
 * ContextSnapshot 线程移交通道），finally 必清。</p>
 *
 * @author lvpb
 */
@Slf4j
public class OutboxDispatcher implements AutoCloseable {

    private final OutboxStore store;
    private final EventTransport transport;
    private final EventTypeRegistry registry;
    private final ScorpioMqProperties properties;
    private final String owner;

    private volatile @Nullable ScheduledExecutorService scheduler;
    private final AtomicBoolean started = new AtomicBoolean(false);
    // 生命周期互斥锁 + 关停标记（start 赋值与 close 读取的竞态防护）
    private final Object lifecycleLock = new Object();
    private volatile boolean closed;

    /**
     * 构造注入。
     *
     * @param store     账本
     * @param transport 投递通道
     * @param registry  事件类型注册表（反序列化映射）
     * @param properties 配置面
     */
    public OutboxDispatcher(OutboxStore store, EventTransport transport,
                            EventTypeRegistry registry, ScorpioMqProperties properties) {
        this.store = store;
        this.transport = transport;
        this.registry = registry;
        this.properties = properties;
        this.owner = "mq@" + InetAddressLoopbackHolder.HOST_NAME;
    }

    /**
     * 启动调度（幂等——装配期调用）。
     */
    public void start() {
        if (!started.compareAndSet(false, true)) {
            return;
        }
        ScorpioMqProperties.Outbox outbox = properties.getOutbox();
        // toMillis 保精度（测试快调度 200ms 场景——toSeconds 会截断为 0 致调度拒绝）
        long intervalMillis = outbox.getDispatchInterval().toMillis();
        ScheduledExecutorService created = Executors.newSingleThreadScheduledExecutor(
                ThreadFactoryBuilder.create()
                        .setNamePrefix("scorpio-mq-dispatcher")
                        .setDaemon(true)
                        .build());
        created.scheduleWithFixedDelay(this::dispatchRound,
                intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
        // 41 号遗留⑥（三A-P2）：start/close 竞态——close 可能在本行赋值前读走
        // null 直接返回，已创建的调度线程泄漏且永不停止（测试上下文反复起停时
        // 累积）。同步互斥 + closed 二次校验：close 先行则就地关停新建执行器。
        synchronized (lifecycleLock) {
            if (closed) {
                created.shutdownNow();
                return;
            }
            this.scheduler = created;
        }
    }

    /**
     * 单轮调度（永不抛——未捕获异常会取消周期任务，全体 try/catch 兜）。
     */
    void dispatchRound() {
        try {
            ScorpioMqProperties.Outbox outbox = properties.getOutbox();
            List<OutboxRecord> claimed =
                    store.claimBatch(owner, outbox.getBatchSize(), outbox.getLeaseDuration());
            for (OutboxRecord record : claimed) {
                // 逐条独立——一条失败不中断批（Q7）
                deliverOne(record);
            }
            cleanupQuietly(outbox.getRetention(), outbox.getCleanupBatch());
        } catch (Exception e) {
            log.error("[scorpio][mq] 调度轮异常（下一轮继续）: {}", e.getMessage(), e);
        }
    }

    /**
     * 单条投递（反序列化 → 上下文重建 → 通道投递 → 状态标记）。
     */
    private void deliverOne(OutboxRecord record) {
        try {
            DomainEvent event = deserialize(record);
            if (ObjectUtil.isNull(event)) {
                // 毒消息：类型未注册——直接 DEAD（Q8 不重试）
                store.markDead(record.getId(), owner, ObjectUtil.defaultIfNull(record.getRetryCount(), 0),
                        "UNKNOWN_EVENT_TYPE");
                log.error("[scorpio][mq] 事件类型未注册直接死信（eventId: {} | eventType: {} | tenantId: {}）",
                        record.getEventId(), record.getEventType(), record.getTenantId());
                return;
            }
            restoreContext(event);
            try {
                transport.deliver(event);
                store.markDelivered(record.getId(), owner);
            } finally {
                clearContext();
            }
        } catch (Exception e) {
            markFailure(record, e);
        }
    }

    /**
     * 反序列化（类型查表 + 解码——任一失败即毒消息 DEAD）。
     *
     * @return 事件；null=类型未注册
     */
    private @Nullable DomainEvent deserialize(OutboxRecord record) {
        try {
            Class<? extends DomainEvent> type = registry.resolve(record.getEventType());
            if (ObjectUtil.isNull(type)) {
                return null;
            }
            return EventPayloadCodec.deserialize(record.getPayload(), type);
        } catch (Exception e) {
            // 反序列化异常=毒消息——直接 DEAD 不重试（Q8），调用方经 markFailure 统一入账
            throw new PoisonMessageException(e);
        }
    }

    /**
     * 失败标记（退避表计算 → markRetry；超限 → markDead）。
     */
    private void markFailure(OutboxRecord record, Exception e) {
        int retryCount = ObjectUtil.defaultIfNull(record.getRetryCount(), 0) + 1;
        String errorType = resolveErrorType(e);
        ScorpioMqProperties.Outbox outbox = properties.getOutbox();
        if (retryCount >= outbox.getMaxRetries() || e instanceof PoisonMessageException) {
            store.markDead(record.getId(), owner, retryCount, errorType);
            log.error("[scorpio][mq] 事件投递死信（eventId: {} | eventType: {} | tenantId: {} | retry: {} | error: {}）",
                    record.getEventId(), record.getEventType(), record.getTenantId(), retryCount, errorType);
            return;
        }
        Duration backoff = backoffOf(retryCount, outbox.getBackoff());
        store.markRetry(record.getId(), owner, retryCount, LocalDateTime.now().plus(backoff), errorType);
        log.warn("[scorpio][mq] 事件投递失败待重试（eventId: {} | eventType: {} | retry: {} | backoff: {}s | error: {}）",
                record.getEventId(), record.getEventType(), retryCount, backoff.toSeconds(), errorType);
    }

    /**
     * 退避取档（Q4 离散 8 档——重试次数超表长后恒用表尾档）。
     */
    private Duration backoffOf(int retryCount, List<Duration> backoff) {
        if (ObjectUtil.isEmpty(backoff)) {
            return Duration.ofSeconds(5);
        }
        int index = Math.min(retryCount - 1, backoff.size() - 1);
        return backoff.get(index);
    }

    private String resolveErrorType(Exception e) {
        return e instanceof PoisonMessageException
                ? "POISON_" + e.getCause().getClass().getSimpleName()
                : e.getClass().getSimpleName();
    }

    /**
     * DELIVERED 过期清理（小批自平衡——每轮附带）。
     */
    private void cleanupQuietly(Duration retention, int batch) {
        try {
            int cleaned = store.cleanupDelivered(LocalDateTime.now().minus(retention), batch);
            if (cleaned > 0) {
                log.info("[scorpio][mq] 保留期清理 {} 条已送达记录", cleaned);
            }
        } catch (Exception e) {
            log.warn("[scorpio][mq] 保留期清理失败（下一轮重试）: {}", e.getMessage());
        }
    }

    private void restoreContext(DomainEvent event) {
        com.lvpb.scorpio.framework.core.context.TenantContext.setTenantId(event.getTenantId());
        if (ObjectUtil.isNotNull(event.getUserId())) {
            // userId-only 重建（事件即发布时刻快照——其余身份字段不编造，消费者可经事件对象取全量）
            com.lvpb.scorpio.framework.core.context.UserContext.set(
                    com.lvpb.scorpio.framework.core.context.UserInfo.builder()
                            .userId(event.getUserId()).build());
        }
        if (StrUtil.isNotBlank(event.getTraceId())) {
            com.lvpb.scorpio.framework.core.context.TraceContext.setTraceId(event.getTraceId());
        }
    }

    private void clearContext() {
        com.lvpb.scorpio.framework.core.context.TenantContext.clear();
        com.lvpb.scorpio.framework.core.context.UserContext.clear();
        com.lvpb.scorpio.framework.core.context.TraceContext.clear();
    }

    /**
     * 生命周期收尾（Spring 推断式 destroy）。
     */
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
     * 毒消息信号（反序列化失败——markFailure 识别后直接 DEAD）。
     */
    static final class PoisonMessageException extends RuntimeException {

        private PoisonMessageException(Throwable cause) {
            super(cause);
        }
    }

    /**
     * 实例标识兜底（本机名——认领者字段可观测）。
     */
    private static final class InetAddressLoopbackHolder {

        static final String HOST_NAME = resolveHostName();

        private static String resolveHostName() {
            try {
                return java.net.InetAddress.getLocalHost().getHostName();
            } catch (Exception e) {
                return "unknown-host";
            }
        }
    }
}
