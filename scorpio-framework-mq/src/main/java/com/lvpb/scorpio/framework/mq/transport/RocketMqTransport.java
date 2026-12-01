package com.lvpb.scorpio.framework.mq.transport;

import cn.hutool.core.util.ObjectUtil;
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

/**
 * RocketMQ 投递通道（追加裁决——queue.type 默认实现，原生 client 自管生命周期）
 *
 * <p><b>技术选型</b>：不用 rocketmq-spring-boot-starter（规避 SB4 兼容风险）——
 * 原生 DefaultMQProducer/DefaultMQPushConsumer，装配期 start、销毁期 shutdown。</p>
 *
 * <p><b>投递语义</b>：deliver=同步发送 broker 成功（账本即 DELIVERED）；消费端
 * <b>专业机制不重造</b>——监听器抛异常返回 RECONSUME_LATER → broker 原生重试
 * 16 次（渐近退避）→ 超限进 %DLQ% 死信队列（RocketMQ 自有 DLQ 管理面）。</p>
 *
 * <p><b>消息契约</b>：topic=scorpio.mq.queue.topic（统一 topic），tag=eventType，
 * keys=eventId——控制台按类型/事件 ID 可查。</p>
 *
 * @author lvpb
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
        // 显式关闭 VIP 通道（listenPort-2=10909——4.x 客户端默认开启的历史包袱；5.x
        // 缺省关但显式声明防升级漂移；未映射 10909 的部署形态下 VIP 连接报
        // RemotingConnectException connect to x:10909 failed）
        producer.setSendMessageWithVIPChannel(false);
        producer.start();

        this.consumer = new DefaultMQPushConsumer(queue.getConsumerGroup());
        consumer.setNamesrvAddr(queue.getNameServer());
        // 41 号遗留⑥（三A-P2）：批消费单条异常整批重投——RocketMQ 推模式
        // 并发监听器的 ack 粒度只到批，无法批内单条 NACK；若 batch>1，
        // 第 N 条异常 RECONSUME_LATER 会把前 N-1 条已消费成功的也重投
        // （下游重复消费）。显式钉 batch=1（当前客户端缺省即 1——显式声明
        // 防配置漂移重新引入该危害），单条异常 → 单条 broker 重试 + DLQ。
        consumer.setConsumeMessageBatchMaxSize(1);
        consumer.subscribe(queue.getTopic(), "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            try {
                messages.forEach(this::consumeOne);
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            } catch (Exception e) {
                // 显式重试信号（批 8 自评审——异常隐式冒泡改为显式 RECONSUME_LATER，
                // broker 原生重试 16 次 + DLQ 兜底）
                log.warn("[scorpio][mq] RocketMQ 消费异常转 broker 重试: {}", e.getMessage());
                return ConsumeConcurrentlyStatus.RECONSUME_LATER;
            }
        });
        consumer.start();
        log.info("[scorpio][mq] RocketMQ Transport 已启动（nameServer: {} | topic: {} | 消费重试交由 broker）",
                queue.getNameServer(), queue.getTopic());
    }

    /**
     * 投递=同步发送 broker（失败抛异常——账本走退避重试）。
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
     * 消费端：tag 提类型 → 注册表查类 → 反序列化 → 上下文重建 → 发 Spring。
     *
     * <p>监听器异常由外层 lambda 之外的业务监听器自行抛出——本通道不吞异常：
     * 事件分发（publishEvent）中监听器抛错会传播出本方法，consumer lambda
     * 需捕获返回 RECONSUME_LATER 交由 broker 重试。</p>
     */
    private void consumeOne(MessageExt messageExt) {
        String payload = new String(messageExt.getBody(), StandardCharsets.UTF_8);
        String eventType = messageExt.getTags();
        Class<? extends DomainEvent> type = registry.resolve(eventType);
        if (ObjectUtil.isNull(type)) {
            log.error("[scorpio][mq] RocketMQ 事件类型未注册丢弃（eventType: {}）", eventType);
            return;
        }
        DomainEvent event = EventPayloadCodec.deserialize(payload, type);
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
