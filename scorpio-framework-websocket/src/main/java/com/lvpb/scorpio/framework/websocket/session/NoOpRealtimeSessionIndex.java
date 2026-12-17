package com.lvpb.scorpio.framework.websocket.session;

import java.util.Optional;
import java.util.Set;

/**
 * 本地档索引：不维护跨节点状态。在线查询只能看 {@link RealtimeSessionRegistry}。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class NoOpRealtimeSessionIndex implements RealtimeSessionIndex {

    @Override
    public void register(Long tenantId, Long userId, String sessionId) {
        // 本地无跨节点索引
    }

    /**
     * unregister。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @param sessionId 会话标识
     */
    @Override
    public void unregister(Long tenantId, Long userId, String sessionId) {
        // 本地无跨节点索引
    }

    /**
     * 返回当前在线节点。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @return 结果
     */
    @Override
    public Set<String> nodesOf(Long tenantId, Long userId) {
        return Set.of();
    }

    /**
     * 返回节点。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @param sessionId 会话标识
     * @return 结果
     */
    @Override
    public Optional<String> nodeOf(Long tenantId, Long userId, String sessionId) {
        return Optional.empty();
    }

    /**
     * clear用户。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     */
    @Override
    public void clearUser(Long tenantId, Long userId) {
        // 本地无跨节点索引
    }
}
