package com.lvpb.scorpio.framework.websocket.server;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.timeout.IdleStateEvent;
import io.netty.handler.timeout.IdleStateHandler;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.TimeUnit;

/**
 * 首帧认证窗口 Handler（36 号 Q5——建立连接后 auth-timeout 内未发
 * CONNECT 即关闭 4401）。
 *
 * <p><b>实现</b>：以连接级 IdleStateHandler（读空闲=认证窗口）承载——
 * 认证成功后本 Handler 自动移除（handleConnect 后 remove 语义经
 * markAuthenticated 由 Dispatcher 触发）；窗口内首个读事件即 CONNECT
 * （其他帧在未认证态被 Dispatcher 拒）。Token 不允许放 URL——本窗口
 * 只等首帧，握手 URL 零 Token。</p>
 *
 * @author lvpb
 */
@Slf4j
public class AuthTimeoutHandler extends IdleStateHandler {

    private final long timeoutMs;
    private volatile boolean authenticated;

    /**
     * 构造注入。
     *
     * @param authTimeout 认证窗口
     */
    public AuthTimeoutHandler(java.time.Duration authTimeout) {
        super(authTimeout.toMillis(), 0, 0, TimeUnit.MILLISECONDS);
        this.timeoutMs = authTimeout.toMillis();
    }

    /**
     * 认证成功标记（Dispatcher 在 CONNECT 处理后调用——移除窗口约束）。
     *
     * @param ctx 上下文
     */
    public void markAuthenticated(ChannelHandlerContext ctx) {
        this.authenticated = true;
        ctx.pipeline().remove(this);
    }

    @Override
    protected void channelIdle(ChannelHandlerContext ctx, IdleStateEvent evt) {
        if (!authenticated) {
            RealtimeSession session = RealtimeSessionRegistry.of(ctx.channel());
            log.info("[scorpio][websocket] 认证超时关闭: session={} window={}ms",
                    ObjectUtil.isNull(session) ? "?" : session.sessionId(), timeoutMs);
            ctx.close();
        }
    }
}
