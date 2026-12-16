package com.lvpb.scorpio.framework.mq.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * profile=reliable，或 outbox.enabled=true（可靠档别名，即使 profile 仍是缺省 local）。
 *
 * @author lvpb
 */
class ReliableProfileCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return ReliableProfileSupport.reliable(context.getEnvironment());
    }
}
