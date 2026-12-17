package com.lvpb.scorpio.framework.core.event;

import java.time.Duration;
import java.util.List;

/**
 * 事件总线契约。实现 Bean 在 {@code scorpio-framework-mq}；未引入该模块时没有可注入实现。
 *
 * <p>{@link #publish(DomainEvent)} 与 {@link #publishBroadcast(DomainEvent)} 在事务提交后发送。
 * {@link #publishReliable(DomainEvent)} 还要 {@code scorpio.mq.profile=reliable} 和 {@code OutboxStore}。
 * 未满足时得到 {@code CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED}（10000005001L）。
 * 日志、审计等观测调用方遇到该码应降级，不要打断业务。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public interface EventBus {

    /**
     * 本地即时投递（进程内，事务提交后语义由 mq 实现保证）。
     *
     * @param event 领域事件
     */
    void publish(DomainEvent event);

    /**
     * 可靠投递（落库/落 MQ，失败可追溯重投）——需 scorpio-framework-mq。
     *
     * @param event 领域事件
     */
    void publishReliable(DomainEvent event);

    /**
     * 延迟投递（指定延迟后发送）。
     *
     * @param event 领域事件
     * @param delay 延迟时长（须为正）
     */
    void publishDelayed(DomainEvent event, Duration delay);

    /**
     * 批量投递（同域事件一次发送，减少交互次数）。
     *
     * @param events 领域事件集合
     */
    void publishBatch(List<? extends DomainEvent> events);

    /**
     * 广播投递（全部实例各收一份）。
     *
     * @param event 领域事件
     */
    void publishBroadcast(DomainEvent event);
}
