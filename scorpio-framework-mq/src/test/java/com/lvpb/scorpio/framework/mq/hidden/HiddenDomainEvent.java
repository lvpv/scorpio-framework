package com.lvpb.scorpio.framework.mq.hidden;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;

/**
 * 不在缺省扫描范围内的事件。
 */
@DomainEventType("mq.test.hidden")
public class HiddenDomainEvent extends DomainEvent {
}
