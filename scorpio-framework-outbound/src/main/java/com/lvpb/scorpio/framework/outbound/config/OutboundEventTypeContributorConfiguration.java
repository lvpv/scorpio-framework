package com.lvpb.scorpio.framework.outbound.config;

import com.lvpb.scorpio.framework.mq.registry.EventTypeContributor;
import com.lvpb.scorpio.framework.outbound.audit.OutboundAuditEvent;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 把出站审计事件登记进 mq 注册表。
 *
 * @author lvpb
 * @since 2026-12-16
 */
@AutoConfiguration
@ConditionalOnClass(EventTypeContributor.class)
public class OutboundEventTypeContributorConfiguration {

    /**
     * @return 出站审计事件
     */
    @Bean
    public EventTypeContributor outboundEventTypeContributor() {
        return () -> List.of(OutboundAuditEvent.class);
    }
}
