package com.lvpb.scorpio.framework.websocket.router;

import com.lvpb.scorpio.framework.websocket.channel.ChannelKey;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 本地路由器。只投本节点会话。
 *
 * @author lvpb
 */
public class LocalRealtimeRouter implements RealtimeRouter {

    private final RealtimeSessionRegistry registry;
    private final WebsocketMetrics metrics;

    /**
     * @param registry 会话注册表
     * @param metrics  指标
     */
    public LocalRealtimeRouter(RealtimeSessionRegistry registry, WebsocketMetrics metrics) {
        this.registry = registry;
        this.metrics = metrics;
    }

    @Override
    public void routeToSession(Long tenantId, Long userId, String sessionId, RealtimeFrame frame) {
        if (sessionId != null) {
            RealtimeSession session = registry.findBySessionId(sessionId);
            if (session == null || !session.isActive()) {
                metrics.undelivered();
                return;
            }
            deliver(session, frame);
            return;
        }
        int sent = 0;
        for (RealtimeSession session : registry.findByUser(tenantId, userId)) {
            if (session.isActive()) {
                deliver(session, frame);
                sent++;
            }
        }
        if (sent == 0) {
            metrics.undelivered();
        }
    }

    @Override
    public void routeToChannel(String channelKey, RealtimeFrame frame) {
        Collection<RealtimeSession> sessions = registry.findByChannel(channelKey);
        for (RealtimeSession session : sessions) {
            if (session.isActive()) {
                deliver(session, frame);
            }
        }
    }

    @Override
    public void kick(Long tenantId, Long userId, String reason) {
        closeLocal(tenantId, userId, reason);
    }

    @Override
    public String mode() {
        return "local";
    }

    /**
     * 先从索引摘掉，再发 kickout 并关闭。第二次调用找不到这些会话。
     */
    protected void closeLocal(Long tenantId, Long userId, String reason) {
        List<RealtimeSession> sessions = registry.detachUser(tenantId, userId);
        if (sessions.isEmpty()) {
            return;
        }
        String why = reason == null || reason.isBlank() ? "kicked" : reason;
        RealtimeFrame frame = RealtimeFrame.message(
                WebsocketConstants.TYPE_AUTH_KICKOUT,
                ChannelKey.user(tenantId, userId).raw(),
                UUID.randomUUID().toString().replace("-", ""),
                Map.of("reason", why));
        for (RealtimeSession session : sessions) {
            if (!session.isActive()) {
                continue;
            }
            deliver(session, frame);
            session.close(WebsocketConstants.CLOSE_KICKED, why);
        }
    }

    protected void deliver(RealtimeSession session, RealtimeFrame frame) {
        session.send(frame);
        metrics.routedLocal();
    }

    protected RealtimeSessionRegistry registry() {
        return registry;
    }

    protected WebsocketMetrics metrics() {
        return metrics;
    }
}
