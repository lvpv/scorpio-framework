package com.lvpb.scorpio.framework.websocket.observe;

import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.util.StringUtils;

/**
 * 在线查询。始终返回本节点快照；若有跨节点索引，额外给出 clusterOnline 判定。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class LocalRealtimePresence {

    private final RealtimeSessionRegistry registry;
    private final RealtimeSessionIndex index;

    /**
     * @param registry 本地会话表
     * @param index    跨节点索引（本地档为空实现）
     */
    public LocalRealtimePresence(RealtimeSessionRegistry registry, RealtimeSessionIndex index) {
        this.registry = registry;
        this.index = index;
    }

    /**
     * @return 本节点连接与用户计数；scope 标明是否仅本节点
     */
    public Map<String, Object> snapshot() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("scope", "local-node");
        map.put("nodeId", !StringUtils.hasText(index.nodeId()) ? "local" : index.nodeId());
        map.put("connections", registry.size());
        map.put("unauthenticated", registry.unauthenticatedSize());
        long authenticatedUsers = registry.all().stream()
                .map(RealtimeSession::principal)
                .filter(Objects::nonNull)
                .map(principal -> principal.tenantId() + ":" + principal.userId())
                .distinct()
                .count();
        map.put("authenticatedUsers", authenticatedUsers);
        Map<Long, Long> byTenant = registry.all().stream()
                .map(RealtimeSession::principal)
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(RealtimePrincipal::tenantId, Collectors.counting()));
        map.put("connectionsByTenant", byTenant);
        map.put("clusterIndexEnabled", !(!StringUtils.hasText(index.nodeId())));
        return Map.copyOf(map);
    }

    /**
     * @param tenantId 租户
     * @param userId   用户
     * @return 该用户在本节点的连接数
     */
    public int connectionsOf(Long tenantId, Long userId) {
        return registry.findByUser(tenantId, userId).size();
    }

    /**
     * 本节点有连接，或跨节点索引登记了该用户。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @return true 在线（本节点或索引）
     */
    public boolean online(Long tenantId, Long userId) {
        return connectionsOf(tenantId, userId) > 0 || index.hasAny(tenantId, userId);
    }
}
