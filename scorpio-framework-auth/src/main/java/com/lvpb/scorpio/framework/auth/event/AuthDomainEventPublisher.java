package com.lvpb.scorpio.framework.auth.event;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.EventBus;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 认证领域事件投递：优先 {@link EventBus}（mq 在场），否则本地
 * {@link ApplicationEventPublisher}，保证无 mq 时登录审计仍可达。
 *
 * @author lvpb
 * @since 2026-12-09
 */
@Slf4j
public final class AuthDomainEventPublisher {

    private AuthDomainEventPublisher() {
    }

    /**
     * 发布领域事件。
     *
     * @param eventBusProvider 事件总线提供方
     * @param springPublisher Spring发布器
     * @param event 事件
     */
    public static void publish(
            @Nullable ObjectProvider<EventBus> eventBusProvider,
            @Nullable ApplicationEventPublisher springPublisher,
            @Nullable DomainEvent event) {
        if (Objects.isNull(event)) {
            return;
        }
        EventBus bus = Objects.isNull(eventBusProvider) ? null : eventBusProvider.getIfAvailable();
        if (Objects.nonNull(bus)) {
            bus.publish(event);
            return;
        }
        if (Objects.nonNull(springPublisher)) {
            springPublisher.publishEvent(event);
            return;
        }
        log.debug("[scorpio][auth] 无 EventBus/ApplicationEventPublisher，跳过 {}",
                event.getClass().getSimpleName());
    }
}
