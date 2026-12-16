package com.lvpb.scorpio.framework.mq.transport;

import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.mq.constant.MqConstants;
import com.lvpb.scorpio.framework.mq.registry.EventContextRestorer;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RStream;
import org.redisson.client.RedisException;
import org.redisson.api.RedissonClient;
import org.redisson.api.stream.StreamMessageId;
import org.redisson.api.stream.StreamAddArgs;
import org.redisson.api.stream.StreamCreateGroupArgs;
import org.redisson.api.stream.StreamReadGroupArgs;
import org.redisson.client.codec.StringCodec;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Redis Stream 投递通道（追加裁决——任意实例消费者拉取，消费者与认领者分离）
 *
 * <p>XADD 成功不算 Outbox DELIVERED。监听器异常不 XACK，消息留在 PEL。
 * 未知类型或反序列化失败写入 {@code {stream}:dead} 后再 XACK 原消息，避免 PEL 被毒消息堵住。</p>
 *
 * <p><b>消费组形态</b>：组 {@code scorpio-mq-relay} 常驻，每实例一个消费者名
 * （组语义=一条消息组内一个消费者收——工作队列）；单守护线程轮询 readGroup
 * → 逐条反序列化+上下文重建+发本实例 Spring → XACK。适用：监听器只在部分
 * 实例部署（如转码 worker），控制端认领的事件要流转过去。</p>
 *
 * @author lvpb
 */
@Slf4j
public class RedisStreamTransport implements EventTransport, AutoCloseable {

    private static final String ENTRY_KEY = "payload";

    private final RedissonClient redisson;
    private final ApplicationEventPublisher eventPublisher;
    private final EventTypeRegistry registry;
    private final String consumerName;
    private final int streamMaxLen;
    private final @Nullable ExecutorService consumerLoop;
    private final AtomicBoolean running = new AtomicBoolean(false);

    /**
     * 构造注入（含消费组初始化与消费循环启动）。
     *
     * @param redisson      Redisson（在场——装配守卫保证）
     * @param eventPublisher Spring 事件发布器
     * @param registry      事件类型注册表
     */
    public RedisStreamTransport(RedissonClient redisson, ApplicationEventPublisher eventPublisher,
                                EventTypeRegistry registry, int streamMaxLen) {
        this.redisson = redisson;
        this.eventPublisher = eventPublisher;
        this.registry = registry;
        this.streamMaxLen = streamMaxLen;
        this.consumerName = MqConstants.STREAM_GROUP + ":" + UUID.randomUUID();
        ExecutorService loop = null;
        try {
            // makeStream：流键缺席时自动建空流（Redis XGROUP CREATE 原生要求
            // 键已存在——MQ 场景首启动先消费后投递时流键未建，无 makeStream
            // 直接 ERR requires the key to exist，本批全量回归实测暴露）
            stream().createGroup(StreamCreateGroupArgs.name(MqConstants.STREAM_GROUP).makeStream());
        } catch (RedisException e) {
            // 41 号遗留⑥（三A-P2）：createGroup 吞异常——原 catch(Exception) 把
            // 连接失败等真实故障也当"组已存在"静默忽略，随后消费循环对不存在的
            // 组空转。只吞 BUSYGROUP（幂等初始化语义——Redisson 4.8 实测 XGROUP
            // 冲突抛 RedisException 带 BUSYGROUP 消息前缀，非 RedisBusyException
            // 类型），其余异常如实抛出（装配失败快暴露优于消费静默失联）。
            if (ObjectUtil.isNull(e.getMessage()) || !e.getMessage().startsWith("BUSYGROUP")) {
                throw e;
            }
            log.info("[scorpio][mq] Stream 消费组已存在（幂等初始化）");
        }
        try {
            loop = Executors.newSingleThreadExecutor(
                    ThreadFactoryBuilder.create().setNamePrefix("scorpio-mq-stream-relay").setDaemon(true).build());
            running.set(true);
            loop.execute(this::consumeLoop);
        } catch (Exception e) {
            log.error("[scorpio][mq] Stream 消费循环启动失败: {}", e.getMessage(), e);
        }
        this.consumerLoop = loop;
    }

    /**
     * 写入 Stream。成功不等于 Outbox 已送达。
     */
    @Override
    public void deliver(DomainEvent event) {
        EventPayloadCodec.requireEventType(event);
        // trimNonStrict 上限：消费组已 ACK 的旧消息裁剪防通道无界增长（批 8 自评审——
        // 原实现只 ACK 不裁剪，长期运行 Stream 膨胀）
        stream().add(StreamAddArgs.entry(ENTRY_KEY, EventPayloadCodec.serialize(event))
                .trimNonStrict().maxLen(streamMaxLen).noLimit());
    }

    @Override
    public boolean completesOutboxOnReturn() {
        return false;
    }

    private RStream<String, String> stream() {
        return redisson.getStream(MqConstants.STREAM_CHANNEL, StringCodec.INSTANCE);
    }

    /**
     * 消费循环（拉取→处理→XACK；空轮休眠 500ms 让出 CPU）。
     */
    private void consumeLoop() {
        while (running.get()) {
            try {
                Map<StreamMessageId, Map<String, String>> messages = stream().readGroup(
                        MqConstants.STREAM_GROUP, consumerName,
                        StreamReadGroupArgs.neverDelivered());
                if (ObjectUtil.isEmpty(messages)) {
                    TimeUnit.MILLISECONDS.sleep(500);
                    continue;
                }
                messages.forEach((id, entry) -> consumeOne(id, entry));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("[scorpio][mq] Stream 消费轮异常（下一轮继续）: {}", e.getMessage());
                sleepQuietly();
            }
        }
    }

    /**
     * 单条消费。监听器异常不确认；未知类型和反序列化失败进死信流后再确认原消息。
     */
    private void consumeOne(StreamMessageId id, Map<String, String> entry) {
        String payload = entry.get(ENTRY_KEY);
        DomainEvent event;
        try {
            event = readEvent(payload);
        } catch (RuntimeException ex) {
            log.error("[scorpio][mq] Stream 毒消息写入死信流（{}）: {}", MqConstants.STREAM_DEAD_CHANNEL, ex.getMessage());
            deadLetter(payload);
            stream().ack(MqConstants.STREAM_GROUP, id);
            return;
        }
        try {
            EventContextRestorer.restore(event);
            try {
                eventPublisher.publishEvent(event);
            } finally {
                EventContextRestorer.clear();
            }
            stream().ack(MqConstants.STREAM_GROUP, id);
        } catch (Exception ex) {
            // 留在 PEL，不 XACK。消费组文档：处理失败不要确认。
            log.error("[scorpio][mq] Stream 监听器失败，消息留在 PEL（不 XACK）: {}", ex.getMessage());
        }
    }

    private DomainEvent readEvent(@Nullable String payload) {
        if (ObjectUtil.isNull(payload)) {
            throw new IllegalStateException("空载荷");
        }
        String eventType = EventPayloadCodec.extractEventType(payload);
        Class<? extends DomainEvent> type = registry.resolve(eventType);
        if (ObjectUtil.isNull(type)) {
            throw new IllegalStateException("未知事件类型: " + eventType);
        }
        try {
            return EventPayloadCodec.deserialize(payload, type);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("反序列化失败", ex);
        }
    }

    private void deadLetter(@Nullable String payload) {
        String body = payload == null ? "" : payload;
        redisson.<String, String>getStream(MqConstants.STREAM_DEAD_CHANNEL, StringCodec.INSTANCE)
                .add(StreamAddArgs.entry(ENTRY_KEY, body).trimNonStrict().maxLen(streamMaxLen).noLimit());
    }

    private void sleepQuietly() {
        try {
            TimeUnit.MILLISECONDS.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * 生命周期收尾（Spring 推断式 destroy）。
     */
    @Override
    public void close() {
        running.set(false);
        if (ObjectUtil.isNotNull(consumerLoop)) {
            consumerLoop.shutdownNow();
        }
    }
}
