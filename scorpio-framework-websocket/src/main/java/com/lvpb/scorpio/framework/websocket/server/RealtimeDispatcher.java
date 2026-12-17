package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.channel.ChannelKey;
import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.protocol.FrameCodec;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.push.RealtimeTypeRegistry;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import com.lvpb.scorpio.framework.websocket.session.NoOpRealtimeSessionIndex;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.CloseWebSocketFrame;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.timeout.IdleState;
import io.netty.handler.timeout.IdleStateEvent;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.util.StringUtils;

/**
 * 帧分发。CONNECT 在绝对截止前完成认证；客户端 PUBLISH 只允许 ROOM/DEVICE，
 * 且必须通过授权器，类型不能是未注册或 {@code auth.*}，出站走 {@link RealtimeRouter}。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class RealtimeDispatcher extends SimpleChannelInboundHandler<TextWebSocketFrame> {

    private final RealtimeAuthenticator authenticator;
    private final ChannelAuthorizer channelAuthorizer;
    private final RealtimeSessionRegistry registry;
    private final ScorpioWebsocketProperties properties;
    private final RealtimeRouter router;
    private final RealtimeTypeRegistry types;
    private final WebsocketMetrics metrics;
    private final RealtimeSessionIndex sessionIndex;

    /**
     * @param authenticator     认证器
     * @param channelAuthorizer 频道授权器，ROOM/DEVICE 缺省拒绝
     * @param registry          会话注册表，挤占锁在这里
     * @param properties        配置
     * @param router            路由器，客户端发布与服务端推送共用
     * @param types             类型表
     * @param metrics           指标
     */
    public RealtimeDispatcher(RealtimeAuthenticator authenticator,
                              ChannelAuthorizer channelAuthorizer,
                              RealtimeSessionRegistry registry,
                              ScorpioWebsocketProperties properties,
                              RealtimeRouter router,
                              RealtimeTypeRegistry types,
                              WebsocketMetrics metrics) {
        this(authenticator, channelAuthorizer, registry, properties, router, types, metrics,
                new NoOpRealtimeSessionIndex());
    }

    /**
     * @param authenticator     认证器
     * @param channelAuthorizer 频道授权器
     * @param registry          会话注册表
     * @param properties        配置
     * @param router            路由器
     * @param types             类型表
     * @param metrics           指标
     * @param sessionIndex      跨节点会话索引
     */
    public RealtimeDispatcher(RealtimeAuthenticator authenticator,
                              ChannelAuthorizer channelAuthorizer,
                              RealtimeSessionRegistry registry,
                              ScorpioWebsocketProperties properties,
                              RealtimeRouter router,
                              RealtimeTypeRegistry types,
                              WebsocketMetrics metrics,
                              RealtimeSessionIndex sessionIndex) {
        this.authenticator = authenticator;
        this.channelAuthorizer = Objects.isNull(channelAuthorizer)
                ? ChannelAuthorizer.DENY_ALL : channelAuthorizer;
        this.registry = registry;
        this.properties = properties;
        this.router = router;
        this.types = types;
        this.metrics = metrics;
        this.sessionIndex = Objects.isNull(sessionIndex) ? new NoOpRealtimeSessionIndex() : sessionIndex;
    }

    /**
     * 通道活跃。
     *
     * @param ctx ctx
     */
    @Override
    public void channelActive(ChannelHandlerContext ctx) {
        RealtimeSession session = new RealtimeSession(newId(), ctx.channel());
        RealtimeSessionRegistry.bind(ctx.channel(), session);
        if (!registry.tryAdmitUnauthenticated(session, properties.getMaxUnauthenticatedConnections())) {
            ctx.writeAndFlush(new CloseWebSocketFrame(WebsocketConstants.CLOSE_OVERLOAD, "未认证连接超限"))
                    .addListener(ChannelFutureListener.CLOSE);
            return;
        }
        ctx.fireChannelActive();
    }

    /**
     * 通道Inactive。
     *
     * @param ctx ctx
     */
    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        RealtimeSession session = RealtimeSessionRegistry.of(ctx.channel());
        if (Objects.nonNull(session)) {
            RealtimePrincipal principal = session.principal();
            if (Objects.nonNull(principal)) {
                sessionIndex.unregister(principal.tenantId(), principal.userId(), session.sessionId());
            }
            registry.unregister(session);
            log.info("[scorpio][websocket] 连接断开: session={}", session.sessionId());
        }
        ctx.fireChannelInactive();
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, TextWebSocketFrame frame) {
        RealtimeSession session = RealtimeSessionRegistry.of(ctx.channel());
        if (Objects.isNull(session)) {
            ctx.close();
            return;
        }
        RealtimeFrame incoming;
        try {
            incoming = FrameCodec.decode(frame, properties.getMaxFrameSize());
        } catch (FrameworkException ex) {
            session.send(RealtimeFrame.error(null, ex.getReason()));
            return;
        } catch (RuntimeException ex) {
            session.send(RealtimeFrame.error(null, WebsocketReason.WEBSOCKET_PROTOCOL_INVALID));
            return;
        }
        if (session.isAuthenticated()) {
            session.touch();
        }
        switch (incoming.op()) {
            case CONNECT -> handleConnect(session, incoming);
            case SUBSCRIBE -> handleSubscribe(session, incoming);
            case UNSUBSCRIBE -> handleUnsubscribe(session, incoming);
            case PUBLISH -> handlePublish(session, incoming);
            case PING -> handlePing(session, incoming);
            case ACK -> handleAck(session, incoming);
            case CLOSE -> session.close(1000, "client close");
            default -> session.send(RealtimeFrame.error(incoming.id(), WebsocketReason.WEBSOCKET_PROTOCOL_INVALID));
        }
    }

    /**
     * 用户事件Triggered。
     *
     * @param ctx ctx
     * @param evt evt
     */
    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        if (evt instanceof IdleStateEvent idle && idle.state() == IdleState.READER_IDLE) {
            RealtimeSession session = RealtimeSessionRegistry.of(ctx.channel());
            if (Objects.nonNull(session)) {
                log.info("[scorpio][websocket] 空闲超时断开: session={}", session.sessionId());
            }
            ctx.close();
            return;
        }
        super.userEventTriggered(ctx, evt);
    }

    /**
     * exceptionCaught。
     *
     * @param ctx ctx
     * @param cause 原因
     */
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.warn("[scorpio][websocket] 连接异常: {}", cause.getMessage());
        ctx.close();
    }

    private void handleConnect(RealtimeSession session, RealtimeFrame frame) {
        if (session.isAuthenticated()) {
            session.send(RealtimeFrame.error(frame.id(), WebsocketReason.WEBSOCKET_PROTOCOL_INVALID));
            return;
        }
        String token = payloadString(frame.payload(), "token");
        if (!StringUtils.hasText(token)) {
            session.close(WebsocketConstants.CLOSE_AUTH_FAILED, "认证失败");
            return;
        }
        String clientCode = payloadString(frame.payload(), "clientCode");
        RealtimePrincipal principal;
        try {
            principal = authenticator.authenticate(token, Objects.isNull(clientCode) ? "unknown" : clientCode);
        } catch (RuntimeException ex) {
            log.warn("[scorpio][websocket] 认证器异常: {}", ex.getMessage());
            session.close(WebsocketConstants.CLOSE_AUTH_FAILED, "认证失败");
            return;
        }
        if (Objects.isNull(principal)) {
            session.close(WebsocketConstants.CLOSE_AUTH_FAILED, "认证失败");
            return;
        }
        session.touch();
        List<RealtimeSession> evicted = registry.bindAuthenticated(
                session, principal, properties.getMaxConnectionsPerUser());
        boolean selfEvicted = false;
        for (RealtimeSession old : evicted) {
            if (old == session) {
                selfEvicted = true;
            }
            RealtimePrincipal oldPrincipal = old.principal();
            if (Objects.nonNull(oldPrincipal)) {
                sessionIndex.unregister(oldPrincipal.tenantId(), oldPrincipal.userId(), old.sessionId());
            }
            old.send(RealtimeFrame.message(
                    WebsocketConstants.TYPE_AUTH_KICKOUT,
                    ChannelKey.user(principal.tenantId(), principal.userId()).raw(),
                    newId(),
                    Map.of("reason", "evicted")));
            old.close(WebsocketConstants.CLOSE_POLICY, "挤占下线");
            log.info("[scorpio][websocket] 挤占下线: tenant={} user={} session={}",
                    principal.tenantId(), principal.userId(), old.sessionId());
        }
        if (selfEvicted || !session.isActive()) {
            return;
        }
        sessionIndex.register(principal.tenantId(), principal.userId(), session.sessionId());
        AuthTimeoutHandler authTimeout = session.channel().pipeline().get(AuthTimeoutHandler.class);
        if (Objects.nonNull(authTimeout)) {
            authTimeout.markAuthenticated();
        }
        session.send(RealtimeFrame.connected(frame.id(), session.sessionId(),
                properties.getHeartbeatInterval().toMillis()));
        log.info("[scorpio][websocket] 会话认证成功: tenant={} user={} session={}",
                principal.tenantId(), principal.userId(), session.sessionId());
    }

    private void handleSubscribe(RealtimeSession session, RealtimeFrame frame) {
        if (rejectIfUnauthenticated(session, frame)) {
            return;
        }
        ChannelKey channel = ChannelKey.parse(frame.channel());
        if (Objects.isNull(channel) || denied(session.principal(), channel)) {
            session.send(RealtimeFrame.error(frame.id(), WebsocketReason.WEBSOCKET_CHANNEL_DENIED));
            return;
        }
        if (session.channels().size() >= properties.getMaxChannelsPerSession()) {
            session.send(RealtimeFrame.error(frame.id(), WebsocketReason.WEBSOCKET_CONNECTION_LIMIT));
            return;
        }
        registry.subscribe(session, channel.raw());
        session.send(RealtimeFrame.subscription(frame.id(), channel.raw(), true));
    }

    private void handleUnsubscribe(RealtimeSession session, RealtimeFrame frame) {
        if (rejectIfUnauthenticated(session, frame)) {
            return;
        }
        if (Objects.nonNull(frame.channel())) {
            registry.unsubscribe(session, frame.channel());
        }
        session.send(RealtimeFrame.subscription(frame.id(), frame.channel(), false));
    }

    private void handlePublish(RealtimeSession session, RealtimeFrame frame) {
        if (rejectIfUnauthenticated(session, frame)) {
            return;
        }
        ChannelKey channel = ChannelKey.parse(frame.channel());
        if (Objects.isNull(channel)
                || (channel.type() != ChannelKey.Type.ROOM && channel.type() != ChannelKey.Type.DEVICE)) {
            session.send(RealtimeFrame.error(frame.id(), WebsocketReason.WEBSOCKET_CHANNEL_DENIED));
            return;
        }
        if (!channelAuthorizer.authorize(session.principal(), channel)) {
            session.send(RealtimeFrame.error(frame.id(), WebsocketReason.WEBSOCKET_CHANNEL_DENIED));
            return;
        }
        if (RealtimeTypeRegistry.reserved(frame.type())) {
            session.send(RealtimeFrame.error(frame.id(), WebsocketReason.WEBSOCKET_TYPE_RESERVED));
            return;
        }
        if (!types.registered(frame.type())) {
            session.send(RealtimeFrame.error(frame.id(), WebsocketReason.WEBSOCKET_TYPE_NOT_REGISTERED));
            return;
        }
        router.routeToChannel(channel.raw(), RealtimeFrame.message(
                frame.type(), channel.raw(), newId(), frame.payload()));
    }

    private void handlePing(RealtimeSession session, RealtimeFrame frame) {
        if (rejectIfUnauthenticated(session, frame)) {
            return;
        }
        RealtimePrincipal principal = session.principal();
        if (!authenticator.checkAlive(principal)) {
            session.send(RealtimeFrame.message(
                    WebsocketConstants.TYPE_AUTH_KICKOUT,
                    ChannelKey.user(principal.tenantId(), principal.userId()).raw(),
                    newId(),
                    Map.of("reason", "token-expired")));
            session.close(WebsocketConstants.CLOSE_KICKED, "Token 失效");
            return;
        }
        session.send(RealtimeFrame.pong(frame.id()));
    }

    private void handleAck(RealtimeSession session, RealtimeFrame frame) {
        if (rejectIfUnauthenticated(session, frame)) {
            return;
        }
        metrics.discardedAck();
    }

    private boolean denied(RealtimePrincipal principal, ChannelKey channel) {
        return switch (channel.type()) {
            case USER -> !principal.tenantId().equals(channel.tenantId())
                    || !String.valueOf(principal.userId()).equals(channel.target());
            case TENANT -> !principal.tenantId().equals(channel.tenantId());
            case PLATFORM -> !principal.hasPermission(WebsocketConstants.PERMISSION_PLATFORM_BROADCAST);
            case ROOM, DEVICE -> !channelAuthorizer.authorize(principal, channel);
        };
    }

    private boolean rejectIfUnauthenticated(RealtimeSession session, RealtimeFrame frame) {
        if (session.isAuthenticated()) {
            return false;
        }
        session.send(RealtimeFrame.error(frame.id(), WebsocketReason.WEBSOCKET_NOT_AUTHENTICATED));
        return true;
    }

    private static String payloadString(Object payload, String key) {
        if (payload instanceof Map<?, ?> map) {
            Object value = map.get(key);
            return Objects.isNull(value) ? null : String.valueOf(value);
        }
        return null;
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
