package com.lvpb.scorpio.framework.websocket.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import java.util.List;
import org.junit.jupiter.api.Test;

class OriginCheckHandlerTest {

    @Test
    void emptyListDoesNotEnforce() {
        OriginCheckHandler handler = new OriginCheckHandler(List.of());
        assertThat(handler.enforced()).isFalse();
        EmbeddedChannel channel = new EmbeddedChannel(handler);
        FullHttpRequest request = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET, "/ws");
        assertTrue(channel.writeInbound(request));
        assertSame(request, channel.readInbound());
        channel.finishAndReleaseAll();
    }

    @Test
    void rejectsMissingOrForeignOrigin() {
        OriginCheckHandler handler = new OriginCheckHandler(List.of("https://admin.example.com"));
        assertThat(handler.enforced()).isTrue();

        EmbeddedChannel missing = new EmbeddedChannel(handler);
        FullHttpRequest noOrigin = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET, "/ws");
        assertFalse(missing.writeInbound(noOrigin));
        FullHttpResponse forbidden = missing.readOutbound();
        assertThat(forbidden.status()).isEqualTo(HttpResponseStatus.FORBIDDEN);
        missing.finishAndReleaseAll();

        EmbeddedChannel ok = new EmbeddedChannel(new OriginCheckHandler(List.of("https://admin.example.com")));
        FullHttpRequest allowed = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET, "/ws");
        allowed.headers().set(HttpHeaderNames.ORIGIN, "https://admin.example.com");
        assertTrue(ok.writeInbound(allowed));
        assertSame(allowed, ok.readInbound());
        ok.finishAndReleaseAll();
    }
}
