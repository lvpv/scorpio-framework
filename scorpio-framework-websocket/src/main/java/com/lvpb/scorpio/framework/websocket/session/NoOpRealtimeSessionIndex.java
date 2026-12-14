package com.lvpb.scorpio.framework.websocket.session;

import java.util.Optional;
import java.util.Set;

/**
 * 本地档索引：不维护跨节点状态。在线查询只能看 {@link RealtimeSessionRegistry}。
 *
 * @author lvpb
 */
public final class NoOpRealtimeSessionIndex implements RealtimeSessionIndex {

    @Override
    public void register(Long tenantId, Long userId, String sessionId) {
        // 本地无跨节点索引
    }

    @Override
    public void unregister(Long tenantId, Long userId, String sessionId) {
        // 本地无跨节点索引
    }

    @Override
    public Set<String> nodesOf(Long tenantId, Long userId) {
        return Set.of();
    }

    @Override
    public Optional<String> nodeOf(Long tenantId, Long userId, String sessionId) {
        return Optional.empty();
    }

    @Override
    public void clearUser(Long tenantId, Long userId) {
        // 本地无跨节点索引
    }
}
