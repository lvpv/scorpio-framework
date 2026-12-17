package com.lvpb.scorpio.framework.mq.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * {@code scorpio.mq.profile=reliable}。
 *
 * @author lvpb
 * @since 2026-12-16
 */
class ReliableProfileCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return ReliableProfileSupport.reliable(context.getEnvironment());
    }
}
