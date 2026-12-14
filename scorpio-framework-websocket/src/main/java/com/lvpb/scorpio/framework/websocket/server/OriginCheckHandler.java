package com.lvpb.scorpio.framework.websocket.server;

import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.util.ReferenceCountUtil;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 浏览器 Origin 校验。配置列表为空时不拦截（原生客户端）。非空时 Origin 必须精确命中其一。
 *
 * @author lvpb
 */
public final class OriginCheckHandler extends ChannelInboundHandlerAdapter {

    private final Set<String> allowed;

    /**
     * @param allowedOrigins 允许的 Origin；空=不校验
     */
    public OriginCheckHandler(List<String> allowedOrigins) {
        this.allowed = allowedOrigins == null
                ? Set.of()
                : allowedOrigins.stream()
                        .filter(origin -> origin != null && !origin.isBlank())
                        .map(origin -> origin.trim().toLowerCase(Locale.ROOT))
                        .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * @return true 已配置白名单
     */
    public boolean enforced() {
        return !allowed.isEmpty();
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof FullHttpRequest request) || allowed.isEmpty()) {
            ctx.fireChannelRead(msg);
            return;
        }
        String origin = request.headers().get(HttpHeaderNames.ORIGIN);
        if (origin != null && allowed.contains(origin.trim().toLowerCase(Locale.ROOT))) {
            ctx.fireChannelRead(msg);
            return;
        }
        DefaultFullHttpResponse response = new DefaultFullHttpResponse(
                HttpVersion.HTTP_1_1, HttpResponseStatus.FORBIDDEN);
        ctx.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        ReferenceCountUtil.release(msg);
    }
}
