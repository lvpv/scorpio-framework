package com.lvpb.scorpio.framework.mq.transport;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.mq.registry.EventContextRestorer;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 本实例投递通道（缺省实现——Q7：谁认领谁消费）
 *
 * <p><b>投递语义</b>：恢复上下文 → 发本实例 Spring 事件 → finally 清。
 * 监听器异常原样上抛（调度器计失败走账本退避/死信——全套状态机）。
 * 全实例同构集群的缺省形态（任何实例都能处理任何事件）。</p>
 *
 * @author lvpb
 */
public class LocalEventTransport implements EventTransport {

    private final ApplicationEventPublisher eventPublisher;

    /**
     * 构造注入。
     *
     * @param eventPublisher Spring 事件发布器
     */
    public LocalEventTransport(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @Override
    public void deliver(DomainEvent event) {
        EventContextRestorer.restore(event);
        try {
            eventPublisher.publishEvent(event);
        } finally {
            EventContextRestorer.clear();
        }
    }
}
