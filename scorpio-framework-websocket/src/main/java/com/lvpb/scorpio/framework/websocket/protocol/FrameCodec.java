package com.lvpb.scorpio.framework.websocket.protocol;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import java.util.Objects;

/**
 * JSON 文本帧与 {@link RealtimeFrame} 的转换。解析失败抛
 * {@link com.lvpb.scorpio.framework.core.exception.FrameworkException}。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class FrameCodec {

    private FrameCodec() {
    }

    /**
     * 解码入站文本帧。
     *
     * @param frame        Netty 文本帧
     * @param maxFrameSize 单帧上限（字节）
     * @return 实时帧
     */
    public static RealtimeFrame decode(TextWebSocketFrame frame, int maxFrameSize) {
        ByteBuf content = frame.content();
        if (content.readableBytes() > maxFrameSize) {
            throw new FrameworkException(WebsocketReason.WEBSOCKET_FRAME_TOO_LARGE);
        }
        String json = content.toString(java.nio.charset.StandardCharsets.UTF_8);
        return decodeJson(json);
    }

    /**
     * 解码 JSON。未知 op 或非法结构抛 {@link WebsocketReason#WEBSOCKET_PROTOCOL_INVALID}。
     *
     * @param json JSON 文本
     * @return 实时帧
     */
    public static RealtimeFrame decodeJson(String json) {
        RawFrame raw;
        try {
            raw = JsonUtils.fromJson(json, RawFrame.class);
        } catch (RuntimeException ex) {
            throw new FrameworkException(WebsocketReason.WEBSOCKET_PROTOCOL_INVALID, ex);
        }
        if (Objects.isNull(raw) || Objects.isNull(raw.op())) {
            throw new FrameworkException(WebsocketReason.WEBSOCKET_PROTOCOL_INVALID);
        }
        FrameOp op;
        try {
            op = FrameOp.valueOf(raw.op());
        } catch (IllegalArgumentException ex) {
            throw new FrameworkException(WebsocketReason.WEBSOCKET_PROTOCOL_INVALID, ex);
        }
        int version = Objects.isNull(raw.version()) ? 1 : raw.version();
        return new RealtimeFrame(op, raw.id(), raw.type(), version,
                raw.channel(), raw.payload(), raw.sessionId(), raw.heartbeat(), raw.messageId(),
                raw.level(), raw.traceId(), raw.timestamp(), raw.sequence(),
                Objects.nonNull(raw.needAck()) && raw.needAck(), raw.errorCode(), raw.errorMessage());
    }

    /**
     * 编码出站帧。
     *
     * @param frame 实时帧
     * @return Netty 文本帧
     */
    public static TextWebSocketFrame encode(RealtimeFrame frame) {
        return new TextWebSocketFrame(JsonUtils.toJson(frame));
    }

    /**
     * Jackson 反序列化用的宽松形态。version 用包装类型，缺省时按 1 处理。
     *
     * @author lvpb
     * @since 2026-12-02
     */
    public record RawFrame(
            String op,
            String id,
            String type,
            Integer version,
            String channel,
            Object payload,
            String sessionId,
            Long heartbeat,
            String messageId,
            String level,
            String traceId,
            Long timestamp,
            Long sequence,
            Boolean needAck,
            Long errorCode,
            String errorMessage) {
    }
}
