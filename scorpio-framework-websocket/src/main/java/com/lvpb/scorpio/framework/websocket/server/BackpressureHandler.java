package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 出站背压。通道不可写时暂停读；持续不可写超过一个空闲周期后以 4429 关闭。
 * 水位本身由 Netty {@code WriteBufferWaterMark} 安装在通道上，单位是字节。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public class BackpressureHandler extends ChannelInboundHandlerAdapter {

    private final long slowCloseDelayMs;
    private final WebsocketMetrics metrics;
    private ScheduledFuture<?> slowClose;
    private final AtomicBoolean slowClosing = new AtomicBoolean();

    /**
     * @param idleTimeout 持续不可写多久后关闭，与读空闲使用同一配置
     * @param metrics     指标，慢关闭记入 slowClosed
     */
    public BackpressureHandler(Duration idleTimeout, WebsocketMetrics metrics) {
        this.slowCloseDelayMs = Math.max(0, idleTimeout.toMillis());
        this.metrics = metrics;
    }

    /**
     * 通道WritabilityChanged。
     *
     * @param ctx ctx
     */
    @Override
    public void channelWritabilityChanged(ChannelHandlerContext ctx) {
        if (ctx.channel().isWritable()) {
            ctx.channel().config().setAutoRead(true);
            cancelSlowClose();
        } else {
            ctx.channel().config().setAutoRead(false);
            scheduleSlowClose(ctx);
        }
        ctx.fireChannelWritabilityChanged();
    }

    /**
     * 通道Inactive。
     *
     * @param ctx ctx
     */
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        cancelSlowClose();
        ctx.fireChannelInactive();
    }

    /**
     * 处理器Removed。
     *
     * @param ctx ctx
     */
    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        cancelSlowClose();
    }

    private void scheduleSlowClose(ChannelHandlerContext ctx) {
        if (Objects.nonNull(slowClose) && !slowClose.isDone()) {
            return;
        }
        slowClose = ctx.executor().schedule(() -> {
            if (!ctx.channel().isActive() || ctx.channel().isWritable()) {
                return;
            }
            if (!slowClosing.compareAndSet(false, true)) {
                return;
            }
            metrics.slowClosed();
            ctx.writeAndFlush(new CloseWebSocketFrame(WebsocketConstants.CLOSE_SLOW_CLIENT, "slow client"))
                    .addListener(ChannelFutureListener.CLOSE);
        }, slowCloseDelayMs, TimeUnit.MILLISECONDS);
    }

    private void cancelSlowClose() {
        ScheduledFuture<?> current = slowClose;
        if (Objects.nonNull(current)) {
            current.cancel(false);
            slowClose = null;
        }
    }
}
