package com.lvpb.scorpio.framework.core.event;

import java.time.Duration;
import java.util.List;

/**
 * 事件总线契约（Q-F1-13：接口在 core，实现在 scorpio-framework-mq）
 *
 * <p><b>重要</b>：本接口的 Spring Bean 实现位于 {@code scorpio-framework-mq}
 * 模块（SpringEventBus）。<b>未引入 mq 模块时，注入本接口将无 Bean</b>——
 * 请补引 {@code scorpio-framework-mq} 依赖。可靠投递还要
 * {@code scorpio.mq.profile=reliable} 和 {@code OutboxStore}。未引入、档位未开或没有 Store 时，
 * {@link #publishReliable(DomainEvent)} 得到
 * {@code CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED}（10000005001L）。
 * 观测类调用方（日志、开放审计、出站审计）在这个码上降级，不打断业务。</p>
 *
 * <p>事务后语义（publish/publishBroadcast 在事务提交后真正发送）由 mq 实现。</p>
 *
 * <p>防雷：本接口为 5 方法冻结契约，已删除的假能力方法（如 publishAndCollect）
 * 禁止复活，由 ArchUnit 契约测试守护。</p>
 *
 * @author lvpb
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
