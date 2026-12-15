package com.lvpb.scorpio.framework.websocket.push;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.websocket.WsFixture;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.router.LocalRealtimeRouter;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 推送契约：未注册类型在调用线程失败；没有认证器不计送达；踢线会关连接。
 */
class RealtimePushContractTest {

    @Test
    void unregisteredTypeFailsOnCallerThread() {
        WebsocketMetrics metrics = new WebsocketMetrics();
        RealtimePushService push = push(metrics, true);
        try {
            assertThatThrownBy(() -> push.pushToUser(1L, 2L, "order.status", Map.of()))
                    .isInstanceOf(FrameworkException.class)
                    .extracting(ex -> ((FrameworkException) ex).getReason())
                    .isEqualTo(WebsocketReason.WEBSOCKET_TYPE_NOT_REGISTERED);
            assertThat(metrics.acceptedCount()).isZero();
        } finally {
            push.shutdown();
        }
    }

    @Test
    void missingAuthenticatorDoesNotCountAccepted() {
        WebsocketMetrics metrics = new WebsocketMetrics();
        RealtimePushService push = push(metrics, false);
        assertThatThrownBy(() -> push.pushToUser(1L, 2L, "system.notice", Map.of("text", "hi")))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(WebsocketReason.WEBSOCKET_AUTHENTICATOR_REQUIRED);
        assertThatThrownBy(() -> push.broadcastPlatform("system.notice", Map.of()))
                .isInstanceOf(FrameworkException.class);
        assertThatThrownBy(() -> push.kick(1L, 2L, "bye"))
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(WebsocketReason.WEBSOCKET_AUTHENTICATOR_REQUIRED);
        assertThat(metrics.acceptedCount()).isZero();
        assertThat(push.stats()).contains("accepted=0").contains("undelivered=0");
    }

    @Test
    void missingSessionIsUndeliveredAfterAccept() {
        WebsocketMetrics metrics = new WebsocketMetrics();
        RealtimePushService push = push(metrics, true);
        try {
            push.pushToUser(1L, 2L, "system.notice", Map.of("ok", true));
            assertThat(metrics.acceptedCount()).isEqualTo(1);
            push.shutdown();
            assertThat(metrics.undeliveredCount()).isEqualTo(1);
            assertThat(push.stats()).contains("accepted=1").contains("undelivered=1");
        } finally {
            push.shutdown();
        }
    }

    @Test
    void kickSendsKickoutThenCloses() {
        WebsocketMetrics metrics = new WebsocketMetrics();
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        LocalRealtimeRouter router = new LocalRealtimeRouter(registry, metrics);
        EmbeddedChannel channel = new EmbeddedChannel();
        RealtimeSession session = new RealtimeSession("s1", channel);
        registry.tryAdmitUnauthenticated(session, 10);
        registry.bindAuthenticated(session, WsFixture.user(1, 2), 5);
        RealtimePushService push = new RealtimePushService(router, WsFixture.types(), metrics, true);
        try {
            push.kick(1L, 2L, "logout");
            var outbound = WsFixture.drain(channel);
            assertThat(WsFixture.framesOf(outbound)).anySatisfy(frame ->
                    assertThat(frame.type()).isEqualTo("auth.kickout"));
            assertThat(WsFixture.closeCodes(outbound)).contains(4408);
            assertThat(channel.isActive()).isFalse();
            assertThat(registry.findByUser(1L, 2L)).isEmpty();
            WsFixture.release(outbound);
        } finally {
            push.shutdown();
            WsFixture.finish(channel);
        }
    }

    private static RealtimePushService push(WebsocketMetrics metrics, boolean authenticatorPresent) {
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        return new RealtimePushService(
                new LocalRealtimeRouter(registry, metrics), WsFixture.types(), metrics, authenticatorPresent);
    }
}
