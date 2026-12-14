package com.lvpb.scorpio.framework.websocket.observe;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import com.lvpb.scorpio.framework.websocket.session.NoOpRealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class LocalRealtimePresenceTest {

    @Test
    void snapshotIsLocalNodeOnly() {
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        EmbeddedChannel channel = new EmbeddedChannel();
        RealtimeSession session = new RealtimeSession("s1", channel);
        assertThat(registry.tryAdmitUnauthenticated(session, 10)).isTrue();
        registry.bindAuthenticated(session,
                new RealtimePrincipal(9L, 8L, "u", "web", "sid", Set.of()), 5);

        LocalRealtimePresence presence = new LocalRealtimePresence(registry, new NoOpRealtimeSessionIndex());
        Map<String, Object> snapshot = presence.snapshot();
        assertThat(snapshot.get("scope")).isEqualTo("local-node");
        assertThat(snapshot.get("connections")).isEqualTo(1);
        assertThat(snapshot.get("authenticatedUsers")).isEqualTo(1L);
        assertThat(presence.connectionsOf(9L, 8L)).isEqualTo(1);
        assertThat(presence.online(9L, 8L)).isTrue();
        assertThat(presence.online(1L, 1L)).isFalse();
        channel.finishAndReleaseAll();
    }

    @Test
    void onlineUsesClusterIndexWhenLocalMiss() {
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        RealtimeSessionIndex index = new RealtimeSessionIndex() {
            @Override
            public void register(Long tenantId, Long userId, String sessionId) {
            }

            @Override
            public void unregister(Long tenantId, Long userId, String sessionId) {
            }

            @Override
            public Set<String> nodesOf(Long tenantId, Long userId) {
                return Set.of("node-b");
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
        LocalRealtimePresence presence = new LocalRealtimePresence(registry, index);
        assertThat(presence.connectionsOf(1L, 2L)).isZero();
        assertThat(presence.online(1L, 2L)).isTrue();
        assertThat(presence.snapshot().get("clusterIndexEnabled")).isEqualTo(true);
    }
}
