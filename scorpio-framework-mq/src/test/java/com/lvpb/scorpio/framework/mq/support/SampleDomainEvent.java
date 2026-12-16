package com.lvpb.scorpio.framework.mq.support;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import lombok.Getter;
import lombok.Setter;

/**
 * 契约测试事件。
 */
@Getter
@Setter
@DomainEventType("mq.test.sample")
public class SampleDomainEvent extends DomainEvent {

    private String note;

    public SampleDomainEvent() {
    }
}
