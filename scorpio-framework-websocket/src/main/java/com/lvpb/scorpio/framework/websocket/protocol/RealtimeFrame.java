package com.lvpb.scorpio.framework.websocket.protocol;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 实时帧（轻量 JSON 文本帧的统一模型）。
 *
 * <p><b>字段语义</b>：op 十二操作；id 幂等 ID（客户端生成——ERROR 回执
 * 对应）；type 消息类型（MESSAGE 帧——稳定字符串）；channel 频道
 * （SUBSCRIBE/PUBLISH/MESSAGE）；payload 载荷（≤64KB——敏感字段禁入）；
 * sequence/needAck IM 预留（首期恒默认）。Core JsonUtils 序列化
 * （Jackson 3——Long 阈值与 LocalDateTime 已治理）。</p>
 *
 * @param op        操作
 * @param id        幂等 ID（可空——服务端生成帧可无）
 * @param type      消息类型（MESSAGE 帧；可空）
 * @param version   协议版本（缺省 1）
 * @param channel   频道（可空——非频道操作）
 * @param payload   载荷（可空；MESSAGE/SUBSCRIBE 等带数据的操作）
 * @param sessionId 会话标识（CONNECTED 帧回填）
 * @param heartbeat 心跳配置（CONNECTED 帧——毫秒）
 * @param messageId 消息标识（MESSAGE 帧——ACK 回执锚）
 * @param level     消息级别（info/warning/error/success——可选）
 * @param traceId   链路标识（可选——排障串联）
 * @param timestamp 时间戳（服务端生成帧填写）
 * @param sequence 序号（IM 预留——首期 null）
 * @param needAck   需确认（IM 预留——首期 false）
 * @param errorCode 错误码（ERROR 帧不再使用 11 位码，保持 null）
 * @param errorMessage 错误消息（ERROR 帧的可读说明）
 * @author lvpb
 * @since 2026-12-02
 */
public record RealtimeFrame(
        FrameOp op,
        @Nullable String id,
        @Nullable String type,
        int version,
        @Nullable String channel,
        @Nullable Object payload,
        @Nullable String sessionId,
        @Nullable Long heartbeat,
        @Nullable String messageId,
        @Nullable String level,
        @Nullable String traceId,
        @Nullable Long timestamp,
        @Nullable Long sequence,
        boolean needAck,
        @Nullable Long errorCode,
        @Nullable String errorMessage) {

    /**
     * 协议版本缺省。
     */
    public RealtimeFrame {
        if (version <= 0) {
            version = 1;
        }
    }

    /**
     * CONNECT 帧便捷构造。
     *
     * @param id         幂等 ID
     * @param token      Bearer Token
     * @param clientCode 客户端标识
     * @return 帧
     */
    public static RealtimeFrame connect(String id, String token, String clientCode) {
        return new RealtimeFrame(FrameOp.CONNECT, id, null, 1, null,
                Map.of("token", token, "clientCode", clientCode), null, null, null,
                null, null, null, null, false, null, null);
    }

    /**
     * CONNECTED 帧便捷构造。
     *
     * @param id           幂等 ID（对应 CONNECT）
     * @param sessionId    会话标识
     * @param heartbeatMs  心跳毫秒
     * @return 帧
     */
    public static RealtimeFrame connected(String id, String sessionId, long heartbeatMs) {
        return new RealtimeFrame(FrameOp.CONNECTED, id, null, 1, null, null,
                sessionId, heartbeatMs, null, null, null, System.currentTimeMillis(),
                null, false, null, null);
    }

    /**
     * MESSAGE 帧便捷构造。
     *
     * @param type      消息类型
     * @param channel   频道
     * @param messageId 消息标识
     * @param payload   载荷
     * @return 帧
     */
    public static RealtimeFrame message(String type, String channel, String messageId, Object payload) {
        return new RealtimeFrame(FrameOp.MESSAGE, null, type, 1, channel, payload,
                null, null, messageId, null, null, System.currentTimeMillis(),
                null, false, null, null);
    }

    /**
     * PONG 帧便捷构造。
     *
     * @param id 对应 PING 的幂等 ID
     * @return 帧
     */
    public static RealtimeFrame pong(String id) {
        return new RealtimeFrame(FrameOp.PONG, id, null, 1, null, null, null, null,
                null, null, null, System.currentTimeMillis(), null, false, null, null);
    }

    /**
     * 订阅或退订回执。op 仍是 SUBSCRIBED，用 payload.subscribed 区分。
     *
     * @param id         对应请求的幂等 ID
     * @param channel    频道
     * @param subscribed true 订阅成功，false 退订后不再订阅
     * @return 帧
     */
    public static RealtimeFrame subscription(@Nullable String id, @Nullable String channel, boolean subscribed) {
        return new RealtimeFrame(FrameOp.SUBSCRIBED, id, null, 1, channel,
                Map.of("subscribed", subscribed), null, null, null, null, null,
                System.currentTimeMillis(), null, false, null, null);
    }

    /**
     * ERROR 帧。type 是原因名 {@link FrameworkReason#reason()}，errorMessage 是可读说明。
     * 不使用 11 位协议码。
     *
     * @param id     对应请求的幂等 ID，可空
     * @param reason 机制原因
     * @return 帧
     */
    public static RealtimeFrame error(@Nullable String id, FrameworkReason reason) {
        return new RealtimeFrame(FrameOp.ERROR, id, reason.reason(), 1, null, null, null, null,
                null, null, null, System.currentTimeMillis(), null, false, null, reason.message());
    }
}
