package com.lvpb.scorpio.framework.websocket.router;

import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;

/**
 * 实时路由器。把一帧送到本节点会话，Redis 档位再广播到其他节点。
 * 不保证对端 TCP 已收下，也不重试。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface RealtimeRouter {

    /**
     * 送到用户的会话。sessionId 非空时只投这一条；为空时投该用户的全部本地会话。
     *
     * @param tenantId  租户
     * @param userId    用户
     * @param sessionId 会话标识，null 表示该用户全部会话
     * @param frame     帧
     */
    void routeToSession(Long tenantId, Long userId, String sessionId, RealtimeFrame frame);

    /**
     * 送到订阅了该频道的会话。
     *
     * @param channelKey 频道 key
     * @param frame      帧
     */
    void routeToChannel(String channelKey, RealtimeFrame frame);

    /**
     * 向该用户的本地会话发送 auth.kickout，再以 4408 关闭。
     * Redis 档位把同一命令广播出去，其他节点只做本地关闭。发布失败不重复发送。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @param reason   原因，写入 kickout 载荷
     */
    void kick(Long tenantId, Long userId, String reason);

    /**
     * 路由形态：local 或 redis。
     *
     * @return 形态名
     */
    String mode();

    /**
     * 释放订阅与线程。缺省无操作。
     */
    default void shutdown() {
    }
}
