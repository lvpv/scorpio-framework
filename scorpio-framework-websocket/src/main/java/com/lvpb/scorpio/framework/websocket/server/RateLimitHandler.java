package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import com.lvpb.scorpio.framework.websocket.protocol.FrameCodec;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.util.ReferenceCountUtil;

/**
 * 每连接入站限流。固定 1 秒桶：本秒配额用尽则丢弃该帧并回 ERROR，不断开连接。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class RateLimitHandler extends ChannelInboundHandlerAdapter {

    private final int messagesPerSecond;
    private final long bytesPerSecond;
    private long windowStart;
    private int messageCount;
    private long byteCount;

    /**
     * @param properties 配置面，使用其中的限流段
     */
    public RateLimitHandler(ScorpioWebsocketProperties properties) {
        this.messagesPerSecond = properties.getRateLimit().getMessagesPerSecond();
        this.bytesPerSecond = properties.getRateLimit().getBytesPerSecond();
    }

    /**
     * 通道Read。
     *
     * @param ctx ctx
     * @param msg msg
     */
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (msg instanceof TextWebSocketFrame frame) {
            long now = System.currentTimeMillis();
            if (now - windowStart >= 1000) {
                windowStart = now;
                messageCount = 0;
                byteCount = 0;
            }
            messageCount++;
            byteCount += frame.content().readableBytes();
            if (messageCount > messagesPerSecond || byteCount > bytesPerSecond) {
                ReferenceCountUtil.release(msg);
                if (ctx.channel().isActive()) {
                    ctx.writeAndFlush(FrameCodec.encode(
                            RealtimeFrame.error(null, WebsocketReason.WEBSOCKET_RATE_LIMITED)));
                }
                return;
            }
        }
        ctx.fireChannelRead(msg);
    }
}
