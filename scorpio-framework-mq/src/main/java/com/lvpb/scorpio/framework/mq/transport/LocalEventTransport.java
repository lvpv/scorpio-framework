package com.lvpb.scorpio.framework.mq.transport;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.mq.registry.EventContextRestorer;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 本实例投递通道（缺省实现——谁认领谁消费）
 *
 * <p>恢复上下文 → 发本实例 Spring 事件 → finally 清。监听器全部成功才返回，
 * 调度器据此才可以标 DELIVERED。监听器异常原样上抛。</p>
 *
 * @author lvpb
 * @since 2026-12-02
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

    /**
     * 投递一条领域事件或日志。
     *
     * @param event 事件
     */
    @Override
    public void deliver(DomainEvent event) {
        EventContextRestorer.restore(event);
        try {
            eventPublisher.publishEvent(event);
        } finally {
            EventContextRestorer.clear();
        }
    }

    /**
     * 投递方法返回时，Outbox 是否已经完成。
     *
     * @return 是否满足
     */
    @Override
    public boolean completesOutboxOnReturn() {
        return true;
    }
}
