package com.lvpb.scorpio.example.genericmq;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;

/**
 * 演示订单创建事件（LOCAL 投递样例）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@DomainEventType("demo.order.created")
public class DemoOrderCreatedEvent extends DomainEvent {

    /** 订单号 */
    private final String orderNo;

    /**
     * @param orderNo 订单号
     */
    public DemoOrderCreatedEvent(String orderNo) {
        this.orderNo = orderNo;
        setAggregateType("Order");
    }

    /**
     * @return 订单号
     */
    public String getOrderNo() {
        return orderNo;
    }
}
