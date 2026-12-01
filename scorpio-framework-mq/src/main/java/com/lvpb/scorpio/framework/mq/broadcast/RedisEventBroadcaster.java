package com.lvpb.scorpio.framework.mq.broadcast;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.mq.constant.MqConstants;
import com.lvpb.scorpio.framework.mq.registry.EventContextRestorer;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RPatternTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.listener.PatternMessageListener;
import org.redisson.client.codec.StringCodec;
import org.springframework.context.ApplicationEventPublisher;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Redis 事件广播器（27 号 Q6——RPatternTopic 模式订阅 + 按类型分子通道）
 *
 * <p><b>三防线</b>（cache 三通道样板移植 + Q6 差异）：</p>
 * <ul>
 *   <li>通道按事件类型分（{@code scorpio:mq:broadcast:{eventType}}——redis-cli
 *       可按类型 MONATOR）；订阅端<b>单模式订阅全收</b>（新事件类型零注册永不漏）</li>
 *   <li>发布者经订阅路径接收（Q6——发布者也是订阅者，不做本地直发防双收）</li>
 *   <li>反序列化失败丢弃+ERROR 不炸订阅线程（毒消息不拖死广播）；事件流断线
 *       窗口如实不补（尽力而为契约——接收方 TTL/校准兜底）</li>
 * </ul>
 *
 * <p><b>到达动作</b>：反序列化 → 上下文重建 → 发本实例 Spring 事件 →
 * finally 清——所有实例的监听器各自执行一次（广播本旨）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class RedisEventBroadcaster implements EventBroadcaster, AutoCloseable {

    private final RedissonClient redisson;
    private final ApplicationEventPublisher eventPublisher;
    private final EventTypeRegistry registry;
    private final @Nullable RPatternTopic topic;
    private final @Nullable Integer listenerId;

    /**
     * 构造注入（含模式订阅注册）。
     *
     * @param redisson      Redisson（在场——装配守卫保证）
     * @param eventPublisher Spring 事件发布器（到达后发本实例）
     * @param registry      事件类型注册表（反序列化映射）
     */
    public RedisEventBroadcaster(RedissonClient redisson, ApplicationEventPublisher eventPublisher,
                                 EventTypeRegistry registry) {
        this.redisson = redisson;
        this.eventPublisher = eventPublisher;
        this.registry = registry;
        RPatternTopic created;
        Integer registered;
        try {
            created = redisson.getPatternTopic(MqConstants.BROADCAST_CHANNEL_PATTERN, StringCodec.INSTANCE);
            registered = created.addListener(String.class,
                    (PatternMessageListener<String>) (pattern, channel, payload) ->
                            onMessage(channel.toString(), payload));
        } catch (Exception e) {
            // 订阅失败降级（fail-open）：EventBus 广播仍可本地直发（broadcaster 在但发布会再试）
            log.error("[scorpio][mq] 广播订阅失败（发布降级本地一发）: {}", e.getMessage(), e);
            created = null;
            registered = null;
        }
        this.topic = created;
        this.listenerId = registered;
    }

    /**
     * 广播发布（尽力而为——失败 WARN 不抛，重投由接收方 TTL 兜）。
     */
    @Override
    public void broadcast(DomainEvent event, String eventType, String payload) {
        if (ObjectUtil.isNull(topic)) {
            // 订阅注册失败的降级路径：本地直发
            log.warn("[scorpio][mq] 广播通道不可用本地直发（{}）", EventPayloadCodec.observeLine(event));
            eventPublisher.publishEvent(event);
            return;
        }
        try {
            // 模式订阅只收不发——发布经具体通道 RTopic（每次 getTopic 轻量复用）
            redisson.getTopic(MqConstants.BROADCAST_CHANNEL_PREFIX + eventType, StringCodec.INSTANCE)
                    .publish(payload);
        } catch (Exception e) {
            log.warn("[scorpio][mq] 广播发布失败（尽力而为——接收方 TTL 兜底）: {}", e.getMessage());
        }
    }

    /**
     * 到达处理：通道名提类型 → 注册表查类 → 反序列化 → 上下文重建 → 发 Spring。
     */
    private void onMessage(String channel, String payload) {
        try {
            String eventType = StrUtil.subAfter(channel, MqConstants.BROADCAST_CHANNEL_PREFIX, false);
            Class<? extends DomainEvent> type = registry.resolve(eventType);
            if (ObjectUtil.isNull(type)) {
                log.error("[scorpio][mq] 广播事件类型未注册丢弃（eventType: {}）", eventType);
                return;
            }
            DomainEvent event = EventPayloadCodec.deserialize(payload, type);
            EventContextRestorer.restore(event);
            try {
                eventPublisher.publishEvent(event);
            } finally {
                EventContextRestorer.clear();
            }
        } catch (Exception e) {
            // 毒消息丢弃+ERROR——不炸订阅线程（Q6）
            log.error("[scorpio][mq] 广播消息处理失败丢弃（channel: {} | 原因: {}）", channel, e.getMessage());
        }
    }

    /**
     * 生命周期收尾（监听退订——Spring 推断式 destroy）。
     */
    @Override
    public void close() {
        RPatternTopic current = topic;
        if (ObjectUtil.isNotNull(current) && ObjectUtil.isNotNull(listenerId)) {
            try {
                current.removeListener(listenerId);
            } catch (Exception e) {
                // 退订失败不阻塞（连接已断场景由 Redisson 自动清理）
            }
        }
    }
}
