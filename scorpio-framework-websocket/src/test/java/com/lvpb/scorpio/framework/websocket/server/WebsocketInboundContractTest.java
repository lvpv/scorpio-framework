package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.websocket.WsFixture;
import com.lvpb.scorpio.framework.websocket.WsFixture.RecordingRouter;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.protocol.FrameOp;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 入站契约：认证截止不被非 CONNECT 续命，坏 Token、跨租户订阅、房间发布和挤占上限。
 */
class WebsocketInboundContractTest {

    @Test
    void nonConnectFramesDoNotExtendAuthDeadline() {
        ScorpioWebsocketProperties properties = WsFixture.properties();
        EmbeddedChannel channel = open(properties, new RecordingRouter(), new WebsocketMetrics());
        try {
            for (int i = 0; i < 5; i++) {
                assertThat(channel.isActive()).isTrue();
                channel.writeInbound(WsFixture.json("{\"op\":\"ACK\",\"id\":\"a" + i + "\"}"));
                WsFixture.advance(channel, 50);
            }
            assertThat(channel.isActive()).isTrue();
            WsFixture.advance(channel, 200);
            List<Object> outbound = WsFixture.drain(channel);
            assertThat(WsFixture.framesOf(outbound))
                    .anySatisfy(frame -> assertThat(frame.type())
                            .isEqualTo(WebsocketReason.WEBSOCKET_NOT_AUTHENTICATED.reason()));
            assertThat(WsFixture.closeCodes(outbound)).contains(4401);
            assertThat(channel.isActive()).isFalse();
            WsFixture.release(outbound);
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void connectInsideWindowCancelsDeadline() {
        EmbeddedChannel channel = open(WsFixture.properties(), new RecordingRouter(), new WebsocketMetrics());
        try {
            WsFixture.advance(channel, 200);
            channel.writeInbound(WsFixture.connect("c1", "ok"));
            List<Object> connected = WsFixture.drain(channel);
            assertThat(WsFixture.framesOf(connected)).anySatisfy(frame -> {
                assertThat(frame.op()).isEqualTo(FrameOp.CONNECTED);
                assertThat(frame.sessionId()).isNotBlank();
            });
            WsFixture.release(connected);
            WsFixture.advance(channel, 1_000);
            List<Object> later = WsFixture.drain(channel);
            assertThat(WsFixture.closeCodes(later)).doesNotContain(4401);
            assertThat(channel.isActive()).isTrue();
            WsFixture.release(later);
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void badTokenClosesWith4403() {
        EmbeddedChannel channel = open(WsFixture.properties(), new RecordingRouter(), new WebsocketMetrics());
        try {
            channel.writeInbound(WsFixture.connect("c1", "bad"));
            List<Object> outbound = WsFixture.drain(channel);
            assertThat(WsFixture.closeCodes(outbound)).contains(4403);
            assertThat(channel.isActive()).isFalse();
            WsFixture.release(outbound);
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void crossTenantSubscribeIsDenied() {
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        EmbeddedChannel channel = open(WsFixture.properties(), new RecordingRouter(), new WebsocketMetrics(), registry);
        try {
            connectOk(channel);
            List<Object> userDenied = subscribe(channel, "s1", "USER:2:9");
            assertDenied(userDenied);
            assertThat(registry.findByChannel("USER:2:9")).isEmpty();
            WsFixture.release(userDenied);

            List<Object> tenantDenied = subscribe(channel, "s2", "TENANT:2");
            assertDenied(tenantDenied);
            assertThat(registry.findByChannel("TENANT:2")).isEmpty();
            WsFixture.release(tenantDenied);

            List<Object> allowed = subscribe(channel, "s3", "USER:1:9");
            assertThat(WsFixture.framesOf(allowed)).anySatisfy(frame -> {
                assertThat(frame.op()).isEqualTo(FrameOp.SUBSCRIBED);
                assertThat(payloadFlag(frame)).isTrue();
            });
            assertThat(registry.findByChannel("USER:1:9")).hasSize(1);
            WsFixture.release(allowed);
            assertThat(channel.isActive()).isTrue();
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void roomAndDeviceWithoutAuthorizerAreDenied() {
        EmbeddedChannel channel = open(WsFixture.properties(), new RecordingRouter(), new WebsocketMetrics());
        try {
            connectOk(channel);
            List<Object> room = subscribe(channel, "r1", "ROOM:1:lobby");
            assertDenied(room);
            WsFixture.release(room);
            List<Object> device = subscribe(channel, "d1", "DEVICE:1:meter");
            assertDenied(device);
            WsFixture.release(device);
            assertThat(channel.isActive()).isTrue();
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void publishKickoutToTenantIsDenied() {
        RecordingRouter router = new RecordingRouter();
        EmbeddedChannel channel = open(WsFixture.properties(), router, new WebsocketMetrics());
        try {
            connectOk(channel);
            channel.writeInbound(WsFixture.json(
                    "{\"op\":\"PUBLISH\",\"id\":\"p1\",\"type\":\"auth.kickout\",\"channel\":\"TENANT:1\","
                            + "\"payload\":{\"reason\":\"x\"}}"));
            List<Object> outbound = WsFixture.drain(channel);
            assertThat(router.channels).isZero();
            assertThat(router.sessions).isZero();
            assertThat(WsFixture.framesOf(outbound)).anySatisfy(frame ->
                    assertThat(frame.type()).isEqualTo(WebsocketReason.WEBSOCKET_CHANNEL_DENIED.reason()));
            assertThat(channel.isActive()).isTrue();
            WsFixture.release(outbound);
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void publishReservedTypeToRoomIsDenied() {
        RecordingRouter router = new RecordingRouter();
        ScorpioWebsocketProperties properties = WsFixture.properties();
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        WebsocketMetrics metrics = new WebsocketMetrics();
        EmbeddedChannel channel = new EmbeddedChannel(
                new AuthTimeoutHandler(properties.getAuthTimeout()),
                new RateLimitHandler(properties),
                new RealtimeDispatcher(WsFixture.allow(WsFixture.user(1, 9)),
                        (principal, key) -> true, registry, properties, router, WsFixture.types(), metrics));
        try {
            channel.writeInbound(WsFixture.connect("c1", "ok"));
            WsFixture.release(WsFixture.drain(channel));
            channel.writeInbound(WsFixture.json(
                    "{\"op\":\"PUBLISH\",\"id\":\"p2\",\"type\":\"auth.kickout\",\"channel\":\"ROOM:1:lobby\","
                            + "\"payload\":{\"reason\":\"x\"}}"));
            List<Object> outbound = WsFixture.drain(channel);
            assertThat(router.channels).isZero();
            assertThat(WsFixture.framesOf(outbound)).anySatisfy(frame ->
                    assertThat(frame.type()).isEqualTo(WebsocketReason.WEBSOCKET_TYPE_RESERVED.reason()));
            assertThat(channel.isActive()).isTrue();
            WsFixture.release(outbound);
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void authenticatedAckIsDiscardedWithoutPong() {
        WebsocketMetrics metrics = new WebsocketMetrics();
        EmbeddedChannel channel = open(WsFixture.properties(), new RecordingRouter(), metrics);
        try {
            connectOk(channel);
            channel.writeInbound(WsFixture.json("{\"op\":\"ACK\",\"id\":\"ack-1\"}"));
            List<Object> outbound = WsFixture.drain(channel);
            assertThat(WsFixture.framesOf(outbound)).noneSatisfy(frame ->
                    assertThat(frame.op()).isEqualTo(FrameOp.PONG));
            assertThat(metrics.discardedAckCount()).isEqualTo(1);
            assertThat(channel.isActive()).isTrue();
            WsFixture.release(outbound);
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void clientCloseUsesNormalClosure() {
        EmbeddedChannel channel = open(WsFixture.properties(), new RecordingRouter(), new WebsocketMetrics());
        try {
            channel.writeInbound(WsFixture.json("{\"op\":\"CLOSE\",\"id\":\"bye\"}"));
            List<Object> outbound = WsFixture.drain(channel);
            assertThat(WsFixture.closeCodes(outbound)).contains(1000).doesNotContain(4401);
            assertThat(channel.isActive()).isFalse();
            WsFixture.release(outbound);
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void unsubscribeReceiptMarksSubscribedFalse() {
        EmbeddedChannel channel = open(WsFixture.properties(), new RecordingRouter(), new WebsocketMetrics());
        try {
            connectOk(channel);
            channel.writeInbound(WsFixture.json("{\"op\":\"UNSUBSCRIBE\",\"id\":\"u1\",\"channel\":\"USER:1:9\"}"));
            List<Object> outbound = WsFixture.drain(channel);
            assertThat(WsFixture.framesOf(outbound)).anySatisfy(frame -> {
                assertThat(frame.op()).isEqualTo(FrameOp.SUBSCRIBED);
                assertThat(payloadFlag(frame)).isFalse();
            });
            WsFixture.release(outbound);
        } finally {
            WsFixture.finish(channel);
        }
    }

    @Test
    void sequentialConnectRespectsPerUserLimit() {
        ScorpioWebsocketProperties properties = WsFixture.properties();
        properties.setMaxConnectionsPerUser(2);
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        List<EmbeddedChannel> channels = new ArrayList<>();
        try {
            for (int i = 0; i < 4; i++) {
                EmbeddedChannel channel = open(properties, new RecordingRouter(), new WebsocketMetrics(), registry);
                channels.add(channel);
                channel.writeInbound(WsFixture.connect("c" + i, "ok"));
            }
            assertThat(registry.findByUser(1L, 9L)).hasSize(2);
            assertThat(channels.stream().filter(EmbeddedChannel::isActive).count()).isEqualTo(2);
        } finally {
            channels.forEach(WsFixture::finish);
        }
    }

    @Test
    void unauthenticatedConnectionsAreCapped() {
        ScorpioWebsocketProperties properties = WsFixture.properties();
        properties.setMaxUnauthenticatedConnections(1);
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        WebsocketMetrics metrics = new WebsocketMetrics();
        RecordingRouter router = new RecordingRouter();
        EmbeddedChannel first = open(properties, router, metrics, registry);
        EmbeddedChannel second = open(properties, router, metrics, registry);
        try {
            assertThat(first.isActive()).isTrue();
            List<Object> outbound = WsFixture.drain(second);
            assertThat(WsFixture.closeCodes(outbound)).contains(4430);
            assertThat(second.isActive()).isFalse();
            assertThat(registry.unauthenticatedSize()).isEqualTo(1);
            WsFixture.release(outbound);
        } finally {
            WsFixture.finish(first);
            WsFixture.finish(second);
        }
    }

    private static EmbeddedChannel open(ScorpioWebsocketProperties properties, RecordingRouter router,
                                        WebsocketMetrics metrics) {
        return open(properties, router, metrics, new RealtimeSessionRegistry());
    }

    private static EmbeddedChannel open(ScorpioWebsocketProperties properties, RecordingRouter router,
                                        WebsocketMetrics metrics, RealtimeSessionRegistry registry) {
        return WsFixture.open(properties, WsFixture.allow(WsFixture.user(1, 9)),
                ChannelAuthorizer.DENY_ALL, registry, router, metrics);
    }

    private static void connectOk(EmbeddedChannel channel) {
        channel.writeInbound(WsFixture.connect("c1", "ok"));
        WsFixture.release(WsFixture.drain(channel));
    }

    private static List<Object> subscribe(EmbeddedChannel channel, String id, String key) {
        channel.writeInbound(WsFixture.json(
                "{\"op\":\"SUBSCRIBE\",\"id\":\"" + id + "\",\"channel\":\"" + key + "\"}"));
        return WsFixture.drain(channel);
    }

    private static void assertDenied(List<Object> outbound) {
        assertThat(WsFixture.framesOf(outbound)).anySatisfy(frame ->
                assertThat(frame.type()).isEqualTo(WebsocketReason.WEBSOCKET_CHANNEL_DENIED.reason()));
    }

    private static boolean payloadFlag(RealtimeFrame frame) {
        if (frame.payload() instanceof java.util.Map<?, ?> map) {
            return Boolean.TRUE.equals(map.get("subscribed"));
        }
        return false;
    }
}
