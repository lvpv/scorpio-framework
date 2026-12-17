package com.lvpb.scorpio.framework.websocket.protocol;

/**
 * 帧操作枚举（十二操作封闭集；version=1 锚：新增操作是
 * 协议升级需 version+1 非向后兼容变更）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum FrameOp {

    /**
     * 客户端→服务端：首帧认证（token+clientCode）
     */
    CONNECT,

    /**
     * 服务端→客户端：认证成功（sessionId+heartbeat 配置）
     */
    CONNECTED,

    /**
     * 客户端→服务端：订阅频道
     */
    SUBSCRIBE,

    /**
     * 服务端→客户端：订阅确认
     */
    SUBSCRIBED,

    /**
     * 客户端→服务端：退订频道
     */
    UNSUBSCRIBE,

    /**
     * 客户端→服务端：发布消息到频道（经授权校验）
     */
    PUBLISH,

    /**
     * 服务端→客户端：推送消息（channel 定向）
     */
    MESSAGE,

    /**
     * 客户端→服务端：心跳
     */
    PING,

    /**
     * 服务端→客户端：心跳应答
     */
    PONG,

    /**
     * 客户端→服务端：消息确认（IM 预留——needAck 消息的回执）
     */
    ACK,

    /**
     * 服务端→客户端：错误（错误码+可读消息）
     */
    ERROR,

    /**
     * 双向：主动关闭（reason 可选）
     */
    CLOSE
}
