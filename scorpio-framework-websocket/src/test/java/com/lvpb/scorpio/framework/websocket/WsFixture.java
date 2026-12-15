package com.lvpb.scorpio.framework.websocket;

import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.protocol.FrameCodec;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.push.RealtimeTypeRegistry;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.server.AuthTimeoutHandler;
import com.lvpb.scorpio.framework.websocket.server.RateLimitHandler;
import com.lvpb.scorpio.framework.websocket.server.RealtimeDispatcher;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.util.ReferenceCounted;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 契约测试共用的通道和帧工具。不连接真实 Redis。
 */
public final class WsFixture {

    private WsFixture() {
    }

    public static ScorpioWebsocketProperties properties() {
        ScorpioWebsocketProperties properties = new ScorpioWebsocketProperties();
        properties.setAuthTimeout(Duration.ofMillis(400));
        properties.setMaxUnauthenticatedConnections(100);
        properties.setMaxConnectionsPerUser(5);
        properties.setIdleTimeout(Duration.ofMillis(200));
        return properties;
    }

    public static RealtimeTypeRegistry types() {
        return new RealtimeTypeRegistry(List.of("auth.kickout", "system.notice", "task.progress"));
    }

    public static RealtimePrincipal user(long tenantId, long userId) {
        return new RealtimePrincipal(tenantId, userId, "u" + userId, "app", "principal-" + userId, java.util.Set.of());
    }

    public static RealtimeAuthenticator allow(RealtimePrincipal principal) {
        return new RealtimeAuthenticator() {
            @Override
            public RealtimePrincipal authenticate(String token, String clientCode) {
                return "bad".equals(token) ? null : principal;
            }

            @Override
            public boolean checkAlive(RealtimePrincipal current) {
                return true;
            }
        };
    }

    public static EmbeddedChannel open(ScorpioWebsocketProperties properties,
                                RealtimeAuthenticator authenticator,
                                ChannelAuthorizer authorizer,
                                RealtimeSessionRegistry registry,
                                RealtimeRouter router,
                                WebsocketMetrics metrics) {
        return new EmbeddedChannel(
                new AuthTimeoutHandler(properties.getAuthTimeout()),
                new RateLimitHandler(properties),
                new RealtimeDispatcher(authenticator, authorizer, registry, properties,
                        router, types(), metrics));
    }

    public static TextWebSocketFrame connect(String id, String token) {
        return new TextWebSocketFrame("{\"op\":\"CONNECT\",\"id\":\"" + id
                + "\",\"payload\":{\"token\":\"" + token + "\",\"clientCode\":\"app\"}}");
    }

    public static TextWebSocketFrame json(String body) {
        return new TextWebSocketFrame(body);
    }

    public static void advance(EmbeddedChannel channel, long millis) {
        channel.advanceTimeBy(millis, TimeUnit.MILLISECONDS);
        channel.runScheduledPendingTasks();
    }

    public static List<Object> drain(EmbeddedChannel channel) {
        List<Object> messages = new ArrayList<>();
        for (;;) {
            Object message = channel.readOutbound();
            if (message == null) {
                break;
            }
            messages.add(message);
        }
        return messages;
    }

    public static List<RealtimeFrame> framesOf(List<Object> messages) {
        List<RealtimeFrame> frames = new ArrayList<>();
        for (Object message : messages) {
            if (message instanceof TextWebSocketFrame text) {
                frames.add(FrameCodec.decode(text, 1_048_576));
            }
        }
        return frames;
    }

    public static List<Integer> closeCodes(List<Object> messages) {
        List<Integer> codes = new ArrayList<>();
        for (Object message : messages) {
            if (message instanceof CloseWebSocketFrame close) {
                codes.add(close.statusCode());
            }
        }
        return codes;
    }

    public static void release(List<Object> messages) {
        for (Object message : messages) {
            if (message instanceof ReferenceCounted counted && counted.refCnt() > 0) {
                counted.release();
            }
        }
    }

    public static void finish(EmbeddedChannel channel) {
        channel.finishAndReleaseAll();
    }

    public static final class RecordingRouter implements RealtimeRouter {
        public int channels;
        public int sessions;
        public int kicks;

        @Override
        public void routeToSession(Long tenantId, Long userId, String sessionId, RealtimeFrame frame) {
            sessions++;
        }

        @Override
        public void routeToChannel(String channelKey, RealtimeFrame frame) {
            channels++;
        }

        @Override
        public void kick(Long tenantId, Long userId, String reason) {
            kicks++;
        }

        @Override
        public String mode() {
            return "local";
        }
    }
}
