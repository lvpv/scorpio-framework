package com.lvpb.scorpio.framework.open.config;

import com.lvpb.scorpio.framework.mq.registry.EventTypeContributor;
import com.lvpb.scorpio.framework.open.audit.OpenApiAuditEvent;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 把 open 审计事件登记进 mq 注册表。
 *
 * @author lvpb
 * @since 2026-12-16
 */
@AutoConfiguration
@ConditionalOnClass(EventTypeContributor.class)
public class OpenEventTypeContributorConfiguration {

    /**
     * @return 开放调用审计事件
     */
    @Bean
    public EventTypeContributor openEventTypeContributor() {
        return () -> List.of(OpenApiAuditEvent.class);
    }
}
