package com.lvpb.scorpio.framework.websocket.protocol;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketFrame;

/**
 * 帧编解码器（36 号 Q3——JSON 文本帧 ↔ RealtimeFrame）。
 *
 * <p><b>单帧上限</b>：64KB 可配（超限 WEBSOCKET_FRAME_TOO_LARGE——入站
 * 在此拦截，Netty 协议层的 maxFrameSize 是前道）。<b>解析失败</b>：
 * WEBSOCKET_PROTOCOL_INVALID（非法 JSON/未知 op——连接不断，回 ERROR
 * 帧，让客户端有机会修正；连续错误由限流兜底）。</p>
 *
 * @author lvpb
 */
public final class FrameCodec {

    private FrameCodec() {
    }

    /**
     * 解码（入站——TextWebSocketFrame → RealtimeFrame）。
     *
     * @param frame       Netty 文本帧
     * @param maxFrameSize 单帧上限（字节）
     * @return 实时帧
     */
    public static RealtimeFrame decode(TextWebSocketFrame frame, int maxFrameSize) {
        ByteBuf content = frame.content();
        if (content.readableBytes() > maxFrameSize) {
            throw new BusinessException(CoreExceptionCode.REQUEST_BODY_TOO_LARGE);
        }
        String json = content.toString(java.nio.charset.StandardCharsets.UTF_8);
        return decodeJson(json);
    }

    /**
     * JSON 解码（字符串 → 帧——未知 op/非法结构抛协议无效）。
     *
     * @param json JSON 文本
     * @return 实时帧
     */
    public static RealtimeFrame decodeJson(String json) {
        RawFrame raw;
        try {
            raw = JsonUtils.fromJson(json, RawFrame.class);
        } catch (Exception e) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        if (ObjectUtil.isNull(raw) || ObjectUtil.isNull(raw.op())) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        FrameOp op;
        try {
            op = FrameOp.valueOf(raw.op());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        int version = ObjectUtil.isNull(raw.version()) ? 1 : raw.version();
        return new RealtimeFrame(op, raw.id(), raw.type(), version,
                raw.channel(), raw.payload(), raw.sessionId(), raw.heartbeat(), raw.messageId(),
                raw.level(), raw.traceId(), raw.timestamp(), raw.sequence(),
                ObjectUtil.isNotNull(raw.needAck()) && raw.needAck(), raw.errorCode(), raw.errorMessage());
    }

    /**
     * 编码（出站——RealtimeFrame → TextWebSocketFrame）。
     *
     * @param frame 实时帧
     * @return Netty 文本帧
     */
    public static TextWebSocketFrame encode(RealtimeFrame frame) {
        String json = JsonUtils.toJson(frame);
        return new TextWebSocketFrame(json);
    }

    /**
     * 原始帧（Jackson 反序列化的宽松形态——可空字段全开+op 字符串；
     * <b>version 用 Integer</b>：客户端帧常缺省 version 字段，原始 int 遇
     * 缺失时 Jackson 3 FAIL_ON_NULL_FOR_PRIMITIVES 抛异常[批内消化坑]——
     * 包装类型+构造期缺省 1）。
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
