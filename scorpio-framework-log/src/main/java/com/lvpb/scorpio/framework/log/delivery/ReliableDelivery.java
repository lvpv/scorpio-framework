package com.lvpb.scorpio.framework.log.delivery;

import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.event.LogLoginRecordedEvent;
import com.lvpb.scorpio.framework.log.event.LogOperationRecordedEvent;
import com.lvpb.scorpio.framework.log.event.LogSecurityRecordedEvent;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;

/**
 * 可靠投递器（RELIABLE：Outbox 落库+mq 投递，进程崩溃可恢复）。
 *
 * <p><b>装配条件</b>：mq 在场（EventBus Bean 在场）才注册——缺席时
 * Router 的 RELIABLE 路由落空降级 ASYNC（降档不降功能）。<b>失败语义</b>：
 * publishReliable 抛码（无 Store/未注册/序列化失败）异常透传——调用方
 * （监听器）catch 记 ERROR 不炸主流程；切面侧 SYNC 阻断语义不适用本档
 * （RELIABLE 的账本原子性由 Outbox 事务绑定保证）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class ReliableDelivery implements LogDelivery {

    private final EventBus eventBus;

    /**
     * 构造注入。
     *
     * @param eventBus 事件总线（mq 的 SpringEventBus——装配层保证在场）
     */
    public ReliableDelivery(EventBus eventBus) {
        this.eventBus = eventBus;
    }

    /**
     * 返回模式。
     *
     * @return 结果
     */
    @Override
    public LogDeliveryMode mode() {
        return LogDeliveryMode.RELIABLE;
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(OperationLogEntry entry) {
        eventBus.publishReliable(new LogOperationRecordedEvent(entry));
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(LoginLogEntry entry) {
        eventBus.publishReliable(new LogLoginRecordedEvent(entry));
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(SecurityLogEntry entry) {
        eventBus.publishReliable(new LogSecurityRecordedEvent(entry));
    }
}
