package com.lvpb.scorpio.example.genericmq;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 mq：LOCAL 投递可达；无 Outbox 时 RELIABLE 拒绝。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericMqIT {

    @Autowired
    private EventBus eventBus;

    @Autowired
    private DemoOrderListener listener;

    /** LOCAL publish 进程内送达 */
    @Test
    void localPublishDeliversToListener() {
        eventBus.publish(new DemoOrderCreatedEvent("PO-1001"));
        assertThat(listener.lastOrderNo()).isEqualTo("PO-1001");
    }

    /** 无 OutboxStore 时可靠投递抛 core 钉死码 */
    @Test
    void reliableWithoutOutboxRejected() {
        assertThatThrownBy(() -> eventBus.publishReliable(new DemoOrderCreatedEvent("PO-x")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED.code());
    }
}
