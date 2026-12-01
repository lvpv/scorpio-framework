package com.lvpb.scorpio.framework.mq.broadcast;

import com.lvpb.scorpio.framework.core.event.DomainEvent;

/**
 * 事件广播器（27 号 Q6——RTopic 实现，Redis 缺席自动降级本地一发）
 *
 * <p><b>职责</b>：事件 JSON 按 {@code scorpio:mq:broadcast:{eventType}} 发 RTopic；
 * 发布者经订阅路径接收（Q6——与 cache 失效广播的 sourceId 自过滤有意不同，
 * 发布者也是订阅者）。Redis 缺席时无本 Bean——EventBus 判 null 本地直发一次
 * +WARN（降级逻辑归 EventBus，本接口不承载）。</p>
 *
 * <p><b>可让渡协作点</b>：Redisson 在场时装配 RedisEventBroadcaster；业务可
 * Bean 覆盖换通道实现。</p>
 *
 * @author lvpb
 */
@FunctionalInterface
public interface EventBroadcaster {

    /**
     * 广播事件 payload（尽力而为——失败不抛出，由实现方记录告警）。
     *
     * @param event     原事件对象（观测用）
     * @param eventType 事件类型码（通道名段——scorpio:mq:broadcast:{eventType}）
     * @param payload  事件 JSON（协议零定制）
     */
    void broadcast(DomainEvent event, String eventType, String payload);
}
