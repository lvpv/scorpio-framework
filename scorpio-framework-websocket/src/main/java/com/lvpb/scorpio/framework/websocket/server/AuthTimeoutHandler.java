package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 首帧认证的绝对截止。计时从 channelActive 开始，读到任何帧都不会重置。
 * 超时发送关闭帧 4401。CONNECT 成功后由分发器调用 {@link #markAuthenticated()} 取消。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class AuthTimeoutHandler extends ChannelInboundHandlerAdapter {

    private final long timeoutMs;
    private ChannelHandlerContext ctx;
    private ScheduledFuture<?> timeout;
    private volatile boolean authenticated;

    /**
     * @param authTimeout 认证截止，从连接建立时起算
     */
    public AuthTimeoutHandler(Duration authTimeout) {
        this.timeoutMs = Math.max(0, authTimeout.toMillis());
    }

    /**
     * 通道活跃。
     *
     * @param ctx ctx
     */
    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        this.ctx = ctx;
        this.timeout = ctx.executor().schedule(this::onTimeout, timeoutMs, TimeUnit.MILLISECONDS);
        ctx.fireChannelActive();
    }

    /**
     * CONNECT 已成功。取消截止并离开 pipeline，之后只保留读空闲计时。
     */
    public void markAuthenticated() {
        authenticated = true;
        cancel();
        if (Objects.nonNull(ctx) && Objects.nonNull(ctx.pipeline().context(this))) {
            ctx.pipeline().remove(this);
        }
    }

    /**
     * 通道Inactive。
     *
     * @param ctx ctx
     */
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        cancel();
        ctx.fireChannelInactive();
    }

    /**
     * 处理器Removed。
     *
     * @param ctx ctx
     */
    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        cancel();
    }

    private void onTimeout() {
        if (authenticated || Objects.isNull(ctx) || !ctx.channel().isActive()) {
            return;
        }
        RealtimeSession session = RealtimeSessionRegistry.of(ctx.channel());
        log.info("[scorpio][websocket] 认证超时关闭: session={} window={}ms",
                Objects.isNull(session) ? "?" : session.sessionId(), timeoutMs);
        ctx.writeAndFlush(new CloseWebSocketFrame(WebsocketConstants.CLOSE_AUTH_TIMEOUT, "认证超时"))
                .addListener(ChannelFutureListener.CLOSE);
    }

    private void cancel() {
        ScheduledFuture<?> current = timeout;
        if (Objects.nonNull(current)) {
            current.cancel(false);
        }
    }
}
