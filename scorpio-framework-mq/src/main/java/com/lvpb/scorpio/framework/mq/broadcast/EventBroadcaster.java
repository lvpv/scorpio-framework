package com.lvpb.scorpio.framework.mq.broadcast;

import com.lvpb.scorpio.framework.core.event.DomainEvent;

/**
 * 事件广播器（RTopic 实现，Redis 缺席自动降级本地一发）
 *
 * <p>事件 JSON 按 {@code scorpio:mq:broadcast:{eventType}} 发布。
 * 发布失败必须抛出，由 EventBus 本机补发恰好一次。本接口不自己再发本地事件。</p>
 *
 * <p><b>可让渡协作点</b>：Redisson 在场时装配 RedisEventBroadcaster；业务可
 * Bean 覆盖换通道实现。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@FunctionalInterface
public interface EventBroadcaster {

    /**
     * 广播事件 payload。失败抛出，调用方决定是否本机补发一次。
     *
     * @param event     原事件对象（观测用）
     * @param eventType 事件类型码（通道名段——scorpio:mq:broadcast:{eventType}）
     * @param payload  事件 JSON（协议零定制）
     */
    void broadcast(DomainEvent event, String eventType, String payload);
}
