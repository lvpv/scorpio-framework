package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.protocol.FrameCodec;
import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;

/**
 * 速率限制 Handler（36 号 Q9——每连接消息速率 20 条/s + 字节速率 1MB/s）。
 *
 * <p><b>实现</b>：滑动窗口计数（每秒一个桶——轻量令牌桶变体：本秒配额
 * 用尽即拒[回 ERROR 帧不断连——瞬时抖动容忍]，持续超限由背压与空闲
 * 治理兜底）。event loop 内纯内存判定零开销。</p>
 *
 * @author lvpb
 */
public class RateLimitHandler extends ChannelInboundHandlerAdapter {

    private final int messagesPerSecond;
    private final long bytesPerSecond;

    // 以下三字段仅在本连接的 event loop（channelRead）内读写——无 volatile
    // 的正确性依赖 Netty 单连接单 event loop 纪律（评审 P1-1：声明隐式约束
    // 使读者可从代码看出线程边界，而非依赖猜测）
    private long windowStart;
    private int messageCount;
    private long byteCount;

    /**
     * 构造注入。
     *
     * @param properties 配置面（限流段）
     */
    public RateLimitHandler(ScorpioWebsocketProperties properties) {
        this.messagesPerSecond = properties.getRateLimit().getMessagesPerSecond();
        this.bytesPerSecond = properties.getRateLimit().getBytesPerSecond();
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof TextWebSocketFrame frame) {
            long now = System.currentTimeMillis();
            if (now - windowStart >= 1000) {
                // 新窗口
                windowStart = now;
                messageCount = 0;
                byteCount = 0;
            }
            messageCount++;
            byteCount += frame.content().readableBytes();
            if (messageCount > messagesPerSecond || byteCount > bytesPerSecond) {
                // P2-6：经 isActive 检查的写路径（半关闭通道直写会抛异常
                // 入 exceptionCaught——虽被兜底但语义不净）
                if (ctx.channel().isActive()) {
                    ctx.writeAndFlush(FrameCodec.encode(
                            RealtimeFrame.error(null,
                                    CoreExceptionCode.TOO_MANY_REQUESTS.code(),
                                    "消息速率超限")));
                }
                return; // 本帧丢弃（连接保持——窗口滚动后恢复）
            }
        }
        super.channelRead(ctx, msg);
    }
}
