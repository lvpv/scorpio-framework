package com.lvpb.scorpio.framework.log.config;

import com.lvpb.scorpio.framework.log.event.LogLoginRecordedEvent;
import com.lvpb.scorpio.framework.log.event.LogOperationRecordedEvent;
import com.lvpb.scorpio.framework.log.event.LogSecurityRecordedEvent;
import com.lvpb.scorpio.framework.mq.registry.EventTypeContributor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 把 log 已有领域事件登记进 mq 注册表。mq 不依赖本模块。
 *
 * @author lvpb
 * @since 2026-12-16
 */
@AutoConfiguration
@ConditionalOnClass(EventTypeContributor.class)
public class LogEventTypeContributorConfiguration {

    /**
     * @return 操作 / 登录 / 安全事件
     */
    @Bean
    public EventTypeContributor logEventTypeContributor() {
        return () -> List.of(
                LogOperationRecordedEvent.class,
                LogLoginRecordedEvent.class,
                LogSecurityRecordedEvent.class);
    }
}
