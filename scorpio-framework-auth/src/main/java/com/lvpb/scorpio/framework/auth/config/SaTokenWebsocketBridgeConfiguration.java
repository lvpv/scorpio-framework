package com.lvpb.scorpio.framework.auth.config;

import com.lvpb.scorpio.framework.auth.websocket.SaTokenRealtimeAuthenticator;
import com.lvpb.scorpio.framework.auth.websocket.WebsocketKickOnAuthEvents;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.push.RealtimePushService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * auth ↔ websocket 桥。websocket 类不在类路径时本配置不加载，auth 零强依赖。
 *
 * @author lvpb
 * @since 2026-12-15
 */
@AutoConfiguration(afterName = {
        "com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketAutoConfiguration"
})
@ConditionalOnClass(name = {
        "com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator",
        "com.lvpb.scorpio.framework.websocket.push.RealtimePushService"
})
public class SaTokenWebsocketBridgeConfiguration {

    /**
     * Sa-Token 实时认证器。业务若自备 RealtimeAuthenticator 则不覆盖。
     *
     * @return 认证器
     */
    @Bean
    @ConditionalOnMissingBean(RealtimeAuthenticator.class)
    public RealtimeAuthenticator saTokenRealtimeAuthenticator() {
        return new SaTokenRealtimeAuthenticator();
    }

    /**
     * 登出/踢人/顶人时关闭 WebSocket。
     *
     * @param pushService 推送（需 websocket enabled 且有认证器）
     * @return 监听器
     */
    @Bean
    @ConditionalOnBean(RealtimePushService.class)
    @ConditionalOnMissingBean(WebsocketKickOnAuthEvents.class)
    public WebsocketKickOnAuthEvents websocketKickOnAuthEvents(RealtimePushService pushService) {
        return new WebsocketKickOnAuthEvents(pushService);
    }
}
