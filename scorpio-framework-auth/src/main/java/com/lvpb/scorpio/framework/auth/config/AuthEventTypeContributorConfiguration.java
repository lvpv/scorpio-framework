package com.lvpb.scorpio.framework.auth.config;

import com.lvpb.scorpio.framework.auth.event.AuthLoginFailureEvent;
import com.lvpb.scorpio.framework.auth.event.AuthLoginSuccessEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserReplacedEvent;
import com.lvpb.scorpio.framework.mq.registry.EventTypeContributor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 把 auth 会话事件登记进 mq 注册表。mq 不依赖 auth。
 *
 * @author lvpb
 * @since 2026-12-16
 */
@AutoConfiguration
@ConditionalOnClass(EventTypeContributor.class)
public class AuthEventTypeContributorConfiguration {

    /**
     * @return 登录、失败、登出、踢人、顶人
     */
    @Bean
    public EventTypeContributor authEventTypeContributor() {
        return () -> List.of(
                AuthLoginSuccessEvent.class,
                AuthLoginFailureEvent.class,
                AuthUserLogoutEvent.class,
                AuthUserKickoutEvent.class,
                AuthUserReplacedEvent.class);
    }
}
