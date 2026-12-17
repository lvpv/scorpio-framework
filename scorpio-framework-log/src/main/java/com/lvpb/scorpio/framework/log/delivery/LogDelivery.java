package com.lvpb.scorpio.framework.log.delivery;

import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;

/**
 * 日志投递器（三模式统一面）。
 *
 * <p>切面与事件监听器只认本接口（投递模式路由），三实现各自封装
 * 档位语义：{@link SyncDelivery} 同事务直写 / {@link AsyncBatchDelivery}
 * 有界队列批量，或 ReliableDelivery 走 Outbox。装配层按实现
 * 注册 {@code Map<LogDeliveryMode, LogDelivery>}——目标模式缺席时
 * 切面降级 ASYNC（降级链：RELIABLE 的 mq 缺席场景）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface LogDelivery {

    /**
     * 本投递器覆盖的模式。
     *
     * @return 模式（非 DEFAULT——DEFAULT 是注解跟随配置的解析前态）
     */
    LogDeliveryMode mode();

    /**
     * 投递操作日志。
     *
     * @param entry 操作日志条目
     */
    void deliver(OperationLogEntry entry);

    /**
     * 投递登录日志。
     *
     * @param entry 登录日志条目
     */
    void deliver(LoginLogEntry entry);

    /**
     * 投递安全日志。
     *
     * @param entry 安全日志条目
     */
    void deliver(SecurityLogEntry entry);
}
