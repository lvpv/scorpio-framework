package com.lvpb.scorpio.framework.mq.transport;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties;
import com.lvpb.scorpio.framework.mq.registry.EventContextRestorer;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.common.message.MessageExt;
import org.springframework.context.ApplicationEventPublisher;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * RocketMQ 投递通道（queue.type 默认实现，原生 client 自管生命周期）
 *
 * <p><b>技术选型</b>：不用 rocketmq-spring-boot-starter（规避 SB4 兼容风险）——
 * 原生 DefaultMQProducer/DefaultMQPushConsumer，装配期 start、销毁期 shutdown。</p>
 *
 * <p>同步发送成功不等于 Outbox DELIVERED。未知类型、反序列化失败、监听器异常都返回
 * RECONSUME_LATER，不返回 CONSUME_SUCCESS。</p>
 *
 * <p><b>消息契约</b>：topic=scorpio.mq.queue.topic（统一 topic），tag=eventType，
 * keys=eventId——控制台按类型/事件 ID 可查。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class RocketMqTransport implements EventTransport, AutoCloseable {

    private final ScorpioMqProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final EventTypeRegistry registry;
    private final DefaultMQProducer producer;
    private final DefaultMQPushConsumer consumer;

    /**
     * 构造注入（含 producer/consumer start）。
     *
     * @param properties      配置面（queue 段：nameServer/topic/双 group）
     * @param eventPublisher  Spring 事件发布器
     * @param registry        事件类型注册表
     * @throws MQClientException start 失败（装配期 fail-fast）
     */
    public RocketMqTransport(ScorpioMqProperties properties, ApplicationEventPublisher eventPublisher,
                             EventTypeRegistry registry) throws MQClientException {
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.registry = registry;
        ScorpioMqProperties.Queue queue = properties.getQueue();

        this.producer = new DefaultMQProducer(queue.getProducerGroup());
        producer.setNamesrvAddr(queue.getNameServer());
        // 关闭 VIP 通道。该通道端口是监听端口减 2（10909）；没单独映射时连接会失败。
        producer.setSendMessageWithVIPChannel(false);
        producer.start();

        this.consumer = new DefaultMQPushConsumer(queue.getConsumerGroup());
        consumer.setNamesrvAddr(queue.getNameServer());
        // 推模式按批确认。批大小大于 1 时，一条失败会把同批已成功的消息重新投递。
        // 固定每批 1 条，失败只重试这一条。
        consumer.setConsumeMessageBatchMaxSize(1);
        consumer.subscribe(queue.getTopic(), "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            for (MessageExt message : messages) {
                try {
                    consumeOne(message);
                } catch (Exception ex) {
                    log.warn("[scorpio][mq] RocketMQ 消费失败，返回 RECONSUME_LATER: {}", ex.getMessage());
                    return ConsumeConcurrentlyStatus.RECONSUME_LATER;
                }
            }
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();
        log.info("[scorpio][mq] RocketMQ Transport 已启动（nameServer: {} | topic: {} | 消费重试交由 broker）",
                queue.getNameServer(), queue.getTopic());
    }

    /**
     * 同步发送。成功不等于 Outbox 已送达。
     */
    @Override
    public void deliver(DomainEvent event) {
        EventPayloadCodec.requireEventType(event);
        try {
            Message message = new Message(
                    properties.getQueue().getTopic(),
                    event.getEventType(),
                    event.getEventId(),
                    EventPayloadCodec.serialize(event).getBytes(StandardCharsets.UTF_8));
            producer.send(message);
        } catch (Exception e) {
            throw new IllegalStateException("RocketMQ 发送失败: " + e.getMessage(), e);
        }
    }

    /**
     * 投递方法返回时，Outbox 是否已经完成。
     *
     * @return 是否满足
     */
    @Override
    public boolean completesOutboxOnReturn() {
        return false;
    }

    /**
     * 未知类型、反序列化失败、监听器异常都抛出，由外层返回 RECONSUME_LATER。
     */
    private void consumeOne(MessageExt messageExt) {
        String payload = new String(messageExt.getBody(), StandardCharsets.UTF_8);
        String eventType = messageExt.getTags();
        Class<? extends DomainEvent> type = registry.resolve(eventType);
        if (Objects.isNull(type)) {
            throw new IllegalStateException("未知事件类型: " + eventType);
        }
        DomainEvent event;
        try {
            event = EventPayloadCodec.deserialize(payload, type);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("反序列化失败", ex);
        }
        EventContextRestorer.restore(event);
        try {
            eventPublisher.publishEvent(event);
        } finally {
            EventContextRestorer.clear();
        }
    }

    /**
     * 生命周期收尾（Spring 推断式 destroy——双端 shutdown）。
     */
    @Override
    public void close() {
        try {
            producer.shutdown();
        } catch (Exception e) {
            log.warn("[scorpio][mq] RocketMQ producer 关闭异常: {}", e.getMessage());
        }
        try {
            consumer.shutdown();
        } catch (Exception e) {
            log.warn("[scorpio][mq] RocketMQ consumer 关闭异常: {}", e.getMessage());
        }
    }
}
