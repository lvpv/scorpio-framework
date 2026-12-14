package com.lvpb.scorpio.framework.websocket.router;

import com.lvpb.scorpio.framework.websocket.WsFixture;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.protocol.FrameOp;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.session.NoOpRealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 发布失败不再把已经本地投过的帧再投一次。发布端口是假的，不起 Redis。
 */
class RedisPublishFailureContractTest {

    @Test
    void channelPublishFailureDoesNotDeliverTwice() {
        Harness harness = harness(new NoOpRealtimeSessionIndex());
        try {
            harness.registry.subscribe(harness.session, "ROOM:1:lobby");
            RealtimeFrame frame = RealtimeFrame.message("system.notice", "ROOM:1:lobby", "m1", Map.of("n", 1));
            harness.router.routeToChannel("ROOM:1:lobby", frame);
            assertDeliveredOnce(harness);
        } finally {
            harness.finish();
        }
    }

    @Test
    void userFanoutPublishFailureDoesNotDeliverTwice() {
        RealtimeSessionIndex index = new RealtimeSessionIndex() {
            @Override
            public void register(Long tenantId, Long userId, String sessionId) {
            }

            @Override
            public void unregister(Long tenantId, Long userId, String sessionId) {
            }

            @Override
            public Set<String> nodesOf(Long tenantId, Long userId) {
                return Set.of("node-a", "node-b");
            }

            @Override
            public Optional<String> nodeOf(Long tenantId, Long userId, String sessionId) {
                return Optional.of("node-b");
            }

            @Override
            public void clearUser(Long tenantId, Long userId) {
            }

            @Override
            public String nodeId() {
                return "node-a";
            }
        };
        Harness harness = harness(index);
        try {
            RealtimeFrame frame = RealtimeFrame.message(
                    "system.notice", "USER:1:2", "m2", Map.of("n", 2));
            harness.router.routeToSession(1L, 2L, null, frame);
            assertDeliveredOnce(harness);
        } finally {
            harness.finish();
        }
    }

    @Test
    void kickPublishFailureClosesOnce() {
        Harness harness = harness(new NoOpRealtimeSessionIndex());
        try {
            harness.router.kick(1L, 2L, "bye");
            List<Object> outbound = WsFixture.drain(harness.channel);
            assertThat(WsFixture.framesOf(outbound)).hasSize(1);
            assertThat(WsFixture.framesOf(outbound).get(0).op()).isEqualTo(FrameOp.MESSAGE);
            assertThat(WsFixture.framesOf(outbound).get(0).type()).isEqualTo("auth.kickout");
            assertThat(WsFixture.closeCodes(outbound)).containsExactly(WebsocketConstants.CLOSE_KICKED);
            assertThat(harness.attempts).hasValue(1);
            assertThat(harness.metrics.routedLocalCount()).isEqualTo(1);
            assertThat(harness.metrics.publishedCount()).isZero();
            assertThat(harness.registry.findByUser(1L, 2L)).isEmpty();
            WsFixture.release(outbound);
        } finally {
            harness.finish();
        }
    }

    private static void assertDeliveredOnce(Harness harness) {
        List<Object> outbound = WsFixture.drain(harness.channel);
        assertThat(WsFixture.framesOf(outbound)).hasSize(1);
        assertThat(harness.attempts.get()).isGreaterThanOrEqualTo(1);
        assertThat(harness.metrics.routedLocalCount()).isEqualTo(1);
        assertThat(harness.metrics.publishedCount()).isZero();
        assertThat(harness.channel.isActive()).isTrue();
        WsFixture.release(outbound);
    }

    private static Harness harness(RealtimeSessionIndex index) {
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        WebsocketMetrics metrics = new WebsocketMetrics();
        AtomicInteger attempts = new AtomicInteger();
        ClusterMessageBus bus = new ClusterMessageBus() {
            @Override
            public void publishBroadcast(String json) {
                attempts.incrementAndGet();
                throw new IllegalStateException("redis down");
            }

            @Override
            public void publishToNode(String nodeId, String json) {
                attempts.incrementAndGet();
                throw new IllegalStateException("redis down");
            }

            @Override
            public void close() {
                // no-op
            }
        };
        EmbeddedChannel channel = new EmbeddedChannel();
        RealtimeSession session = new RealtimeSession("s1", channel);
        registry.tryAdmitUnauthenticated(session, 10);
        registry.bindAuthenticated(session, WsFixture.user(1, 2), 5);
        RedisRealtimeRouter router = new RedisRealtimeRouter(registry, bus, "node-a", metrics, index);
        return new Harness(registry, metrics, attempts, channel, session, router);
    }

    private record Harness(
            RealtimeSessionRegistry registry,
            WebsocketMetrics metrics,
            AtomicInteger attempts,
            EmbeddedChannel channel,
            RealtimeSession session,
            RedisRealtimeRouter router) {

        void finish() {
            router.shutdown();
            WsFixture.finish(channel);
        }
    }
}
