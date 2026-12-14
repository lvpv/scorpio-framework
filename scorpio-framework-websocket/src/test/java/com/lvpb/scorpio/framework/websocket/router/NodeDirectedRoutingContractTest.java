package com.lvpb.scorpio.framework.websocket.router;

import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 用户定向按索引发节点主题，不打广播；索引未命中记 undelivered。
 */
class NodeDirectedRoutingContractTest {

    @Test
    void userRouteUsesNodeTopicsNotBroadcast() {
        RecordingBus bus = new RecordingBus();
        MemoryIndex index = new MemoryIndex("node-a");
        index.forceNode("remote-s1", "node-b");
        WebsocketMetrics metrics = new WebsocketMetrics();
        RedisRealtimeRouter router = new RedisRealtimeRouter(
                new RealtimeSessionRegistry(), bus, "node-a", metrics, index);

        router.routeToSession(1L, 2L, null,
                RealtimeFrame.message("system.notice", "USER:1:2", "m1", Map.of("x", 1)));

        assertThat(bus.broadcasts).isEmpty();
        assertThat(bus.nodes).containsExactly("node-b");
        assertThat(metrics.publishedCount()).isEqualTo(1);
        assertThat(metrics.undeliveredCount()).isZero();
        router.shutdown();
    }

    @Test
    void missingIndexIsUndeliveredWithoutBroadcast() {
        RecordingBus bus = new RecordingBus();
        WebsocketMetrics metrics = new WebsocketMetrics();
        RedisRealtimeRouter router = new RedisRealtimeRouter(
                new RealtimeSessionRegistry(), bus, "node-a", metrics, new MemoryIndex("node-a"));

        router.routeToSession(1L, 2L, "ghost",
                RealtimeFrame.message("system.notice", "USER:1:2", "m2", Map.of()));

        assertThat(bus.broadcasts).isEmpty();
        assertThat(bus.nodes).isEmpty();
        assertThat(metrics.undeliveredCount()).isEqualTo(1);
        router.shutdown();
    }

    @Test
    void channelStillUsesBroadcast() {
        RecordingBus bus = new RecordingBus();
        WebsocketMetrics metrics = new WebsocketMetrics();
        RedisRealtimeRouter router = new RedisRealtimeRouter(
                new RealtimeSessionRegistry(), bus, "node-a", metrics, new MemoryIndex("node-a"));
        router.routeToChannel("ROOM:1:lobby",
                RealtimeFrame.message("system.notice", "ROOM:1:lobby", "m3", Map.of()));
        assertThat(bus.broadcasts).hasSize(1);
        assertThat(bus.nodes).isEmpty();
        router.shutdown();
    }

    private static final class RecordingBus implements ClusterMessageBus {
        final List<String> broadcasts = new ArrayList<>();
        final List<String> nodes = new ArrayList<>();

        @Override
        public void publishBroadcast(String json) {
            broadcasts.add(json);
        }

        @Override
        public void publishToNode(String nodeId, String json) {
            nodes.add(nodeId);
        }

        @Override
        public void close() {
            // no-op
        }
    }

    private static final class MemoryIndex implements RealtimeSessionIndex {
        private final String nodeId;
        private final Map<String, Set<String>> members = new ConcurrentHashMap<>();
        private final Map<String, String> forcedNode = new ConcurrentHashMap<>();

        MemoryIndex(String nodeId) {
            this.nodeId = nodeId;
        }

        void forceNode(String sessionId, String remoteNode) {
            forcedNode.put(sessionId, remoteNode);
            members.computeIfAbsent(key(1L, 2L), k -> ConcurrentHashMap.newKeySet())
                    .add(remoteNode + ":" + sessionId);
        }

        @Override
        public void register(Long tenantId, Long userId, String sessionId) {
            members.computeIfAbsent(key(tenantId, userId), k -> ConcurrentHashMap.newKeySet())
                    .add(nodeId + ":" + sessionId);
        }

        @Override
        public void unregister(Long tenantId, Long userId, String sessionId) {
            Set<String> set = members.get(key(tenantId, userId));
            if (set != null) {
                set.remove(nodeId + ":" + sessionId);
                String remote = forcedNode.get(sessionId);
                if (remote != null) {
                    set.remove(remote + ":" + sessionId);
                }
            }
        }

        @Override
        public Set<String> nodesOf(Long tenantId, Long userId) {
            Set<String> nodes = new LinkedHashSet<>();
            for (String member : members.getOrDefault(key(tenantId, userId), Set.of())) {
                int colon = member.indexOf(':');
                if (colon > 0) {
                    nodes.add(member.substring(0, colon));
                }
            }
            return nodes;
        }

        @Override
        public Optional<String> nodeOf(Long tenantId, Long userId, String sessionId) {
            if (forcedNode.containsKey(sessionId)) {
                return Optional.of(forcedNode.get(sessionId));
            }
            String suffix = ":" + sessionId;
            for (String member : members.getOrDefault(key(tenantId, userId), Set.of())) {
                if (member.endsWith(suffix)) {
                    return Optional.of(member.substring(0, member.indexOf(':')));
                }
            }
            return Optional.empty();
        }

        @Override
        public void clearUser(Long tenantId, Long userId) {
            members.remove(key(tenantId, userId));
        }

        @Override
        public String nodeId() {
            return nodeId;
        }

        private static String key(Long tenantId, Long userId) {
            return tenantId + ":" + userId;
        }
    }
}
