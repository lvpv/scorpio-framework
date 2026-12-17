package com.lvpb.scorpio.framework.mq.registry;

import com.lvpb.scorpio.framework.core.event.DomainEvent;

import java.util.Collection;

/**
 * 框架模块向事件注册表贡献已有 {@code @DomainEventType} 事件。
 *
 * <p>{@code event-packages} 为空时不扫描 classpath。各模块用本扩展点登记自己的事件，
 * mq 不反向依赖这些模块。</p>
 *
 * @author lvpb
 * @since 2026-12-16
 */
@FunctionalInterface
public interface EventTypeContributor {

    /**
     * @return 要注册的事件类；空集合表示没有
     */
    Collection<Class<? extends DomainEvent>> contribute();
}
