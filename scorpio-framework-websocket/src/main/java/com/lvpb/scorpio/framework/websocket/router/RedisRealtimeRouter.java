package com.lvpb.scorpio.framework.websocket.router;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.DisposableBean;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Redis 路由器。用户/会话定向按索引发到节点主题；频道与踢线走广播。
 * 本地已投成功后发布失败不再双投。
 *
 * <p>undelivered：定向会话在本节点与索引中都不存在，或索引命中但发布失败。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class RedisRealtimeRouter extends LocalRealtimeRouter implements DisposableBean {

    static final String KIND_SESSION = "session";
    static final String KIND_CHANNEL = "channel";
    static final String KIND_KICK = "kick";

    private final String nodeId;
    private final RealtimeSessionIndex index;
    private final ClusterMessageBus bus;
    private boolean closed;

    /**
     * 生产构造：订阅广播 + 本节点主题，并持有会话索引。
     *
     * @param registry 会话注册表
     * @param redisson Redisson
     * @param nodeId   本节点
     * @param metrics  指标
     * @param index    会话索引
     */
    public RedisRealtimeRouter(RealtimeSessionRegistry registry, RedissonClient redisson,
                               String nodeId, WebsocketMetrics metrics, RealtimeSessionIndex index) {
        super(registry, metrics);
        this.nodeId = nodeId;
        this.index = index;
        RTopic broadcast = redisson.getTopic(WebsocketConstants.ROUTE_BROADCAST_CHANNEL);
        RTopic nodeTopic = redisson.getTopic(WebsocketConstants.ROUTE_NODE_CHANNEL_PREFIX + nodeId);
        int broadcastListener = broadcast.addListener(String.class, (c, message) -> onRemote(message));
        int nodeListener = nodeTopic.addListener(String.class, (c, message) -> onRemote(message));
        this.bus = new ClusterMessageBus() {
            @Override
            public void publishBroadcast(String json) {
                broadcast.publish(json);
            }

            @Override
            public void publishToNode(String targetNode, String json) {
                redisson.getTopic(WebsocketConstants.ROUTE_NODE_CHANNEL_PREFIX + targetNode).publish(json);
            }

            @Override
            public void close() {
                broadcast.removeListener(broadcastListener);
                nodeTopic.removeListener(nodeListener);
            }
        };
        log.info("[scorpio][websocket] Redis 路由已订阅: node={} broadcast={} nodeTopic={}",
                nodeId, WebsocketConstants.ROUTE_BROADCAST_CHANNEL,
                WebsocketConstants.ROUTE_NODE_CHANNEL_PREFIX + nodeId);
    }

    /**
     * 可替换总线。测试用，不连接 Redis。
     *
     * @param registry 会话注册表
     * @param bus      消息总线
     * @param nodeId   本节点
     * @param metrics  指标
     * @param index    会话索引
     */
    public RedisRealtimeRouter(RealtimeSessionRegistry registry, ClusterMessageBus bus,
                               String nodeId, WebsocketMetrics metrics, RealtimeSessionIndex index) {
        super(registry, metrics);
        this.nodeId = nodeId;
        this.index = index;
        this.bus = bus;
    }

    /**
     * 路由To会话。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @param sessionId 会话标识
     * @param frame 帧
     */
    @Override
    public void routeToSession(Long tenantId, Long userId, String sessionId, RealtimeFrame frame) {
        if (Objects.nonNull(sessionId)) {
            RealtimeSession session = registry().findBySessionId(sessionId);
            if (Objects.nonNull(session) && session.isActive()) {
                deliver(session, frame);
                return;
            }
            Optional<String> remote = index.nodeOf(tenantId, userId, sessionId);
            if (remote.isEmpty() || nodeId.equals(remote.get())) {
                metrics().undelivered();
                return;
            }
            if (!publishNode(remote.get(), RouteEnvelope.session(nodeId, tenantId, userId, sessionId, frame))) {
                metrics().undelivered();
            }
            return;
        }
        int sent = 0;
        for (RealtimeSession session : registry().findByUser(tenantId, userId)) {
            if (session.isActive()) {
                deliver(session, frame);
                sent++;
            }
        }
        Set<String> remotes = new HashSet<>(index.nodesOf(tenantId, userId));
        remotes.remove(nodeId);
        int publishedOk = 0;
        for (String remote : remotes) {
            if (publishNode(remote, RouteEnvelope.session(nodeId, tenantId, userId, null, frame))) {
                publishedOk++;
            }
        }
        if (sent == 0 && publishedOk == 0) {
            metrics().undelivered();
        }
    }

    /**
     * 路由To通道。
     *
     * @param channelKey 通道键
     * @param frame 帧
     */
    @Override
    public void routeToChannel(String channelKey, RealtimeFrame frame) {
        for (RealtimeSession session : registry().findByChannel(channelKey)) {
            if (session.isActive()) {
                deliver(session, frame);
            }
        }
        publishBroadcast(RouteEnvelope.channel(nodeId, channelKey, frame));
    }

    /**
     * kick。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @param reason 原因
     */
    @Override
    public void kick(Long tenantId, Long userId, String reason) {
        closeLocal(tenantId, userId, reason);
        index.clearUser(tenantId, userId);
        publishBroadcast(RouteEnvelope.kick(nodeId, tenantId, userId, reason));
    }

    /**
     * 返回模式。
     *
     * @return 文本
     */
    @Override
    public String mode() {
        return "redis";
    }

    /**
     * shutdown。
     */
    @Override
    public synchronized void shutdown() {
        if (closed) {
            return;
        }
        closed = true;
        bus.close();
        index.shutdown();
    }

    /**
     * destroy。
     */
    @Override
    public void destroy() {
        shutdown();
    }

    private boolean publishBroadcast(RouteEnvelope envelope) {
        try {
            bus.publishBroadcast(JsonUtils.toJson(envelope));
            metrics().published();
            return true;
        } catch (Exception ex) {
            log.error("[scorpio][websocket] 跨节点广播失败，本节点已投递的帧不会再投一次", ex);
            return false;
        }
    }

    private boolean publishNode(String targetNode, RouteEnvelope envelope) {
        try {
            bus.publishToNode(targetNode, JsonUtils.toJson(envelope));
            metrics().published();
            return true;
        } catch (Exception ex) {
            log.error("[scorpio][websocket] 节点定向发布失败: node={}", targetNode, ex);
            return false;
        }
    }

    private void onRemote(String message) {
        try {
            RouteEnvelope envelope = JsonUtils.fromJson(message, RouteEnvelope.class);
            if (Objects.isNull(envelope) || nodeId.equals(envelope.fromNode())) {
                return;
            }
            String kind = Objects.isNull(envelope.kind()) ? "" : envelope.kind();
            switch (kind) {
                case KIND_CHANNEL -> {
                    for (RealtimeSession session : registry().findByChannel(envelope.channel())) {
                        if (session.isActive() && Objects.nonNull(envelope.frame())) {
                            deliver(session, envelope.frame());
                        }
                    }
                }
                case KIND_SESSION -> deliverRemoteSession(envelope);
                case KIND_KICK -> {
                    closeLocal(envelope.tenantId(), envelope.userId(), envelope.reason());
                    index.clearUser(envelope.tenantId(), envelope.userId());
                }
                default -> log.warn("[scorpio][websocket] 未知路由信封: {}", kind);
            }
        } catch (Exception ex) {
            log.warn("[scorpio][websocket] 路由信封解析失败: {}", ex.getMessage());
        }
    }

    private void deliverRemoteSession(RouteEnvelope envelope) {
        if (Objects.isNull(envelope.frame())) {
            return;
        }
        if (Objects.nonNull(envelope.sessionId())) {
            RealtimeSession session = registry().findBySessionId(envelope.sessionId());
            if (Objects.nonNull(session) && session.isActive()) {
                deliver(session, envelope.frame());
            }
            return;
        }
        for (RealtimeSession session : registry().findByUser(envelope.tenantId(), envelope.userId())) {
            if (session.isActive()) {
                deliver(session, envelope.frame());
            }
        }
    }

    /**
     * 跨节点信封。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    record RouteEnvelope(
            String fromNode,
            String kind,
            Long tenantId,
            Long userId,
            String sessionId,
            String channel,
            String reason,
            RealtimeFrame frame) {

        static RouteEnvelope session(String fromNode, Long tenantId, Long userId,
                                     String sessionId, RealtimeFrame frame) {
            return new RouteEnvelope(fromNode, KIND_SESSION, tenantId, userId, sessionId, null, null, frame);
        }

        static RouteEnvelope channel(String fromNode, String channelKey, RealtimeFrame frame) {
            return new RouteEnvelope(fromNode, KIND_CHANNEL, null, null, null, channelKey, null, frame);
        }

        static RouteEnvelope kick(String fromNode, Long tenantId, Long userId, String reason) {
            return new RouteEnvelope(fromNode, KIND_KICK, tenantId, userId, null, null, reason, null);
        }
    }
}
