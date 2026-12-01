package com.lvpb.scorpio.example.genericmq;

import java.util.concurrent.atomic.AtomicReference;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * LOCAL 投递接收端。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class DemoOrderListener {

    /** 最近收到的订单号 */
    private final AtomicReference<String> lastOrderNo = new AtomicReference<>();

    /**
     * @param event 订单创建事件
     */
    @EventListener
    public void onCreated(DemoOrderCreatedEvent event) {
        lastOrderNo.set(event.getOrderNo());
    }

    /**
     * @return 最近订单号
     */
    public String lastOrderNo() {
        return lastOrderNo.get();
    }
}
