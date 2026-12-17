package com.lvpb.scorpio.framework.websocket.router;

import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;

import java.time.Duration;

/**
 * Redis 档位的路由器与会话索引工厂。只有类路径存在 Redisson 时才会注册实现。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public interface ClusterRouterFactory {

    /**
     * 容器里是否已有 RedissonClient。
     *
     * @return true 有客户端
     */
    boolean clientAvailable();

    /**
     * 创建会话索引。
     *
     * @param nodeId 本节点
     * @param ttl    索引 TTL
     * @return 索引
     */
    RealtimeSessionIndex createIndex(String nodeId, Duration ttl);

    /**
     * 创建 Redis 路由器（订阅广播与本节点主题）。
     *
     * @param registry 会话注册表
     * @param metrics  指标
     * @param nodeId   本节点标识
     * @param index    会话索引
     * @return 路由器
     */
    RealtimeRouter createRouter(RealtimeSessionRegistry registry, WebsocketMetrics metrics,
                                String nodeId, RealtimeSessionIndex index);
}
