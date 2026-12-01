package com.lvpb.scorpio.framework.websocket.router;

import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;

/**
 * 实时路由器 SPI（36 号 Q7——跨实例路由的核心设计点）。
 *
 * <p><b>语义</b>：把一帧投递到"应该收到它的连接"——本地直投或跨节点
 * 转发。两实现分级：本地（默认单实例）/ Redis（cache 在场自动升级）。
 * best-effort：不保证送达（未送达进指标不重试——可靠投递归消息中心）。</p>
 *
 * @author lvpb
 */
public interface RealtimeRouter {

    /**
     * 路由帧到指定会话（用户定向推送）。
     *
     * @param tenantId  租户
     * @param userId    用户
     * @param sessionId 会话标识（null=该用户全部会话）
     * @param frame     帧
     */
    void routeToSession(Long tenantId, Long userId, String sessionId, RealtimeFrame frame);

    /**
     * 路由帧到频道（订阅该频道的全部会话——本节点直投+跨节点广播）。
     *
     * @param channelKey 频道 key
     * @param frame      帧
     */
    void routeToChannel(String channelKey, RealtimeFrame frame);

    /**
     * 路由形态描述（自知日志用）。
     *
     * @return 形态名（local/redis）
     */
    String mode();
}
