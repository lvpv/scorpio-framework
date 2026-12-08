package com.lvpb.scorpio.framework.auth.event;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.EventBus;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 认证领域事件投递：优先 {@link EventBus}（mq 在场），否则本地
 * {@link ApplicationEventPublisher}，保证无 mq 时登录审计仍可达。
 */
@Slf4j
public final class AuthDomainEventPublisher {

    private AuthDomainEventPublisher() {
    }

    public static void publish(
            @Nullable ObjectProvider<EventBus> eventBusProvider,
            @Nullable ApplicationEventPublisher springPublisher,
            @Nullable DomainEvent event) {
        if (ObjectUtil.isNull(event)) {
            return;
        }
        EventBus bus = ObjectUtil.isNull(eventBusProvider) ? null : eventBusProvider.getIfAvailable();
        if (ObjectUtil.isNotNull(bus)) {
            bus.publish(event);
            return;
        }
        if (ObjectUtil.isNotNull(springPublisher)) {
            springPublisher.publishEvent(event);
            return;
        }
        log.debug("[scorpio][auth] 无 EventBus/ApplicationEventPublisher，跳过 {}",
                event.getClass().getSimpleName());
    }
}
