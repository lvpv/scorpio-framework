package com.lvpb.scorpio.framework.mq.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 可靠档不装配 redis/queue 通道，避免写出成功被当成送达，也避免启动期去连对端。
 *
 * @author lvpb
 * @since 2026-12-16
 */
class RemoteTransportPermittedCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return !ReliableProfileSupport.reliable(context.getEnvironment());
    }
}
