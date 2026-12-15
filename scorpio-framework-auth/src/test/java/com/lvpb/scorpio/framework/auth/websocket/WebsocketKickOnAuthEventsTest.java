package com.lvpb.scorpio.framework.auth.websocket;

import com.lvpb.scorpio.framework.auth.event.AuthUserKickoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserLogoutEvent;
import com.lvpb.scorpio.framework.auth.event.AuthUserReplacedEvent;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.push.RealtimePushService;
import com.lvpb.scorpio.framework.websocket.push.RealtimeTypeRegistry;
import com.lvpb.scorpio.framework.websocket.router.LocalRealtimeRouter;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 登出/踢人事件应调用 kick，不依赖真 Netty。
 */
class WebsocketKickOnAuthEventsTest {

    @Test
    void logoutKickoutReplacedInvokeKick() {
        AtomicInteger kicks = new AtomicInteger();
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        WebsocketMetrics metrics = new WebsocketMetrics();
        RealtimePushService push = new RealtimePushService(
                new LocalRealtimeRouter(registry, metrics) {
                    @Override
                    public void kick(Long tenantId, Long userId, String reason) {
                        kicks.incrementAndGet();
                    }
                },
                new RealtimeTypeRegistry(List.of("auth.kickout", "system.notice", "task.progress")),
                metrics,
                true);
        WebsocketKickOnAuthEvents listener = new WebsocketKickOnAuthEvents(push);
        listener.onLogout(new AuthUserLogoutEvent(8L, 9L, "u", null, null, null, null, null, null));
        listener.onKickout(new AuthUserKickoutEvent(8L, 9L, "u", null, null, null, null, null, null));
        listener.onReplaced(new AuthUserReplacedEvent(8L, 9L, "u", null, null, null, null, null, null));
        assertThat(kicks).hasValue(3);
        push.shutdown();
    }

    @Test
    void missingTenantOrUserIsIgnored() {
        AtomicInteger kicks = new AtomicInteger();
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        WebsocketMetrics metrics = new WebsocketMetrics();
        RealtimePushService push = new RealtimePushService(
                new LocalRealtimeRouter(registry, metrics) {
                    @Override
                    public void kick(Long tenantId, Long userId, String reason) {
                        kicks.incrementAndGet();
                    }
                },
                new RealtimeTypeRegistry(List.of("auth.kickout")),
                metrics,
                true);
        new WebsocketKickOnAuthEvents(push)
                .onLogout(new AuthUserLogoutEvent(null, 9L, "u", null, null, null, null, null, null));
        assertThat(kicks).hasValue(0);
        push.shutdown();
    }
}
