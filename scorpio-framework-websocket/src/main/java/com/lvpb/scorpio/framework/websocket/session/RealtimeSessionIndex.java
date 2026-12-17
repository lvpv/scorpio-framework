package com.lvpb.scorpio.framework.websocket.session;

import java.util.Optional;
import java.util.Set;

/**
 * 跨节点会话索引。本地档为空实现；Redis 档维护
 * {@code scorpio:ws:session:{tenantId}:{userId} → Set&lt;nodeId:sessionId&gt;}。
 *
 * <p>在线查询可诚实回答「本节点或索引是否有连接」。用户定向推送按索引发到节点主题，
 * 不再对用户消息打满广播。频道广播仍走全集群主题（频道索引后置）。</p>
 *
 * @author lvpb
 * @since 2026-12-15
 */
public interface RealtimeSessionIndex {

    /**
     * 登记本节点会话。
     *
     * @param tenantId  租户
     * @param userId    用户
     * @param sessionId 连接会话标识
     */
    void register(Long tenantId, Long userId, String sessionId);

    /**
     * 摘掉本节点会话。
     *
     * @param tenantId  租户
     * @param userId    用户
     * @param sessionId 连接会话标识
     */
    void unregister(Long tenantId, Long userId, String sessionId);

    /**
     * 该用户在哪些节点有连接。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @return 节点 id 集合，可空
     */
    Set<String> nodesOf(Long tenantId, Long userId);

    /**
     * 指定会话落在哪个节点。
     *
     * @param tenantId  租户
     * @param userId    用户
     * @param sessionId 会话
     * @return 节点 id；索引没有则为空
     */
    Optional<String> nodeOf(Long tenantId, Long userId, String sessionId);

    /**
     * 是否有任何节点登记了该用户。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @return true 索引非空
     */
    default boolean hasAny(Long tenantId, Long userId) {
        return !nodesOf(tenantId, userId).isEmpty();
    }

    /**
     * 清除该用户全部索引项（踢线后）。
     *
     * @param tenantId 租户
     * @param userId   用户
     */
    void clearUser(Long tenantId, Long userId);

    /**
     * 释放资源。缺省无操作。
     */
    default void shutdown() {
    }

    /**
     * 本节点标识。本地空实现返回空串。
     *
     * @return 节点 id
     */
    default String nodeId() {
        return "";
    }
}
