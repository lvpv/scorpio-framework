package com.lvpb.scorpio.framework.mq.transport;

import com.lvpb.scorpio.framework.core.event.DomainEvent;

/**
 * 事件投递通道。
 *
 * <p>local：deliver 返回表示本进程监听器已全部成功，调度器可以标 DELIVERED。
 * redis / queue：写出成功不算完成，{@link #completesOutboxOnReturn()} 必须为 false。
 * 对端 ack 能回写同一 Outbox 行之前，可靠档拒绝这两种通道。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface EventTransport {

    /**
     * 投递一条事件。抛异常表示本条失败。
     *
     * @param event 事件
     */
    void deliver(DomainEvent event);

    /**
     * deliver 正常返回后，本进程监听器是否已经全部成功。
     *
     * @return local 为 true；写出到 Redis / Rocket 为 false
     */
    boolean completesOutboxOnReturn();
}
