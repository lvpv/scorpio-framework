package com.lvpb.scorpio.framework.websocket.server;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.IdUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.channel.ChannelKey;
import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.protocol.FrameCodec;
import com.lvpb.scorpio.framework.websocket.protocol.FrameOp;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.http.websocketx.TextWebSocketFrame;
import io.netty.handler.timeout.IdleStateEvent;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * 实时分发器（36 号——Pipeline 终点：帧语义路由）。
 *
 * <p><b>处理矩阵</b>：CONNECT（首帧认证+CONNECTED 回执+用户连接数治理
 * [挤占语义]）/ SUBSCRIBE（四规则校验+SUBSCRIBED 回执）/ UNSUBSCRIBE /
 * PUBLISH（经授权后转 MESSAGE 广播给频道订阅者——首期简单直转）/
 * PING（PONG+Token 生命周期检查）/ 其余（协议错误回 ERROR）。
 * <b>event loop 零阻塞纪律</b>：认证/授权均为内存判定（fast-path）；
 * Token 校验若涉 IO 由 RealtimeAuthenticator 实现方自行异步化（javadoc
 * 契约条款）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class RealtimeDispatcher extends SimpleChannelInboundHandler<TextWebSocketFrame> {

    private final RealtimeAuthenticator authenticator;
    private final ChannelAuthorizer channelAuthorizer;
    private final RealtimeSessionRegistry registry;
    private final ScorpioWebsocketProperties properties;

    // 41 号遗留⑥（三A-P2）：认证挤占竞态——同一用户并发 CONNECT 时
    // attachPrincipal 与连接数治理分属不同 event loop，快照式
    // check-then-act 互不可见（双重踢同一最旧会话/受害者选择不确定）。
    // 按用户条带锁把 attach+治理串成原子两步（临界区纯内存判定，微秒级；
    // 64 条带固定开销，无按用户无界增长）。
    private static final int CONNECT_LOCK_STRIPES = 64;
    private final Object[] connectLocks = createStripedLocks();

    private static Object[] createStripedLocks() {
        Object[] locks = new Object[CONNECT_LOCK_STRIPES];
        for (int i = 0; i < locks.length; i++) {
            locks[i] = new Object();
        }
        return locks;
    }

    private Object connectLock(Long tenantId, Long userId) {
        int stripe = Math.floorMod((tenantId + ":" + userId).hashCode(), CONNECT_LOCK_STRIPES);
        return connectLocks[stripe];
    }

    /**
     * 构造注入。
     *
     * @param authenticator    认证器
     * @param channelAuthorizer 频道授权器
     * @param registry         会话注册表
     * @param properties       配置面
     */
    public RealtimeDispatcher(RealtimeAuthenticator authenticator,
                              ChannelAuthorizer channelAuthorizer,
                              RealtimeSessionRegistry registry,
                              ScorpioWebsocketProperties properties) {
        this.authenticator = authenticator;
        this.channelAuthorizer = channelAuthorizer;
        this.registry = registry;
        this.properties = properties;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, TextWebSocketFrame frame) {
        RealtimeSession session = RealtimeSessionRegistry.of(ctx.channel());
        if (ObjectUtil.isNull(session)) {
            ctx.close();
            return;
        }
        RealtimeFrame incoming;
        try {
            incoming = FrameCodec.decode(frame, properties.getMaxFrameSize());
        } catch (BusinessException e) {
            // 解析失败回 ERROR 不断连（客户端可修正；连续错误限流兜底）
            session.send(RealtimeFrame.error(null, e.getCode(),
                    ObjectUtil.isNull(e.getMessage()) ? "协议帧解析失败" : e.getMessage()));
            return;
        } catch (Exception e) {
            session.send(RealtimeFrame.error(null,
                    CoreExceptionCode.INVALID_PARAM.code(), "协议帧解析失败"));
            return;
        }
        session.touch();
        switch (incoming.op()) {
            case CONNECT -> handleConnect(session, incoming);
            case SUBSCRIBE -> handleSubscribe(session, incoming);
            case UNSUBSCRIBE -> handleUnsubscribe(session, incoming);
            case PUBLISH -> handlePublish(session, incoming);
            case PING -> handlePing(session, incoming);
            case ACK -> session.send(RealtimeFrame.pong(incoming.id())); // ACK 首期按 PONG 语义确认
            default -> session.send(RealtimeFrame.error(incoming.id(),
                    CoreExceptionCode.INVALID_PARAM.code(),
                    "客户端不允许发送 " + incoming.op()));
        }
    }

    private void handleConnect(RealtimeSession session, RealtimeFrame frame) {
        if (session.isAuthenticated()) {
            session.send(RealtimeFrame.error(frame.id(),
                    CoreExceptionCode.INVALID_PARAM.code(), "重复认证"));
            return;
        }
        String token = payloadString(frame.payload(), "token");
        String clientCode = payloadString(frame.payload(), "clientCode");
        if (ObjectUtil.isNull(token)) {
            session.close(WebsocketConstants.CLOSE_AUTH_FAILED, "缺少 token");
            return;
        }
        RealtimePrincipal principal = authenticator.authenticate(token,
                ObjectUtil.isNull(clientCode) ? "unknown" : clientCode);
        if (ObjectUtil.isNull(principal)) {
            session.close(WebsocketConstants.CLOSE_AUTH_FAILED, "认证失败");
            return;
        }
        // 遗留⑥：attach+治理同锁原子（并发 CONNECT 同用户时治理看到一致视图）
        synchronized (connectLock(principal.tenantId(), principal.userId())) {
            session.authorize(principal);
            registry.attachPrincipal(session);
            enforceUserConnectionLimit(session, principal);
        }
        // 认证成功 → 解除首帧窗口（P0-1/P0-2 评审修复：markAuthenticated 此前
        // 从未被调用——AuthTimeoutHandler 残留 pipeline 使认证后连接的空闲容忍
        // 被静默砍到 5s[auth-timeout]，静默浏览型页面[CONNECT 后等推送不发帧]
        // 5 秒必被误杀；自移除后 pipeline 只剩外层 60s IdleState 单一时间线）
        AuthTimeoutHandler authTimeout = session.channel().pipeline().get(AuthTimeoutHandler.class);
        if (ObjectUtil.isNotNull(authTimeout)) {
            authTimeout.markAuthenticated(session.channel().pipeline().firstContext());
        }
        session.send(RealtimeFrame.connected(frame.id(), session.sessionId(),
                properties.getHeartbeatInterval().toMillis()));
        log.info("[scorpio][websocket] 会话认证成功: tenant={} user={} client={} session={}",
                principal.tenantId(), principal.userId(), principal.clientCode(), session.sessionId());
    }

    /**
     * 用户连接数治理（挤占语义——超上限关最旧）。
     */
    private void enforceUserConnectionLimit(RealtimeSession session, RealtimePrincipal principal) {
        int limit = properties.getMaxConnectionsPerUser();
        if (limit <= 0) {
            return;
        }
        List<RealtimeSession> sessions = registry.findByUserOldestFirst(
                principal.tenantId(), principal.userId());
        while (sessions.size() > limit) {
            RealtimeSession oldest = sessions.removeFirst();
            if (!oldest.isActive()) {
                continue; // 已关闭（注册表移除异步滞后）——跳过不重复踢
            }
            // 挤占用 kickout MESSAGE 帧（P1-2 修复：与 Token 失效踢出同形态——
            // 客户端单一处理入口；原 ERROR+errorCode=0 无语义[协议面噪音]）
            oldest.send(RealtimeFrame.message(WebsocketConstants.TYPE_AUTH_KICKOUT,
                    "USER:" + principal.tenantId() + ":" + principal.userId(),
                    IdUtil.fastSimpleUUID(), Map.of("reason", "evicted")));
            oldest.close(WebsocketConstants.CLOSE_POLICY, "挤占下线");
            log.info("[scorpio][websocket] 挤占最旧连接: tenant={} user={} session={}",
                    principal.tenantId(), principal.userId(), oldest.sessionId());
        }
    }

    private void handleSubscribe(RealtimeSession session, RealtimeFrame frame) {
        if (requireAuthed(session, frame)) {
            return;
        }
        ChannelKey channel = ChannelKey.parse(frame.channel());
        if (ObjectUtil.isNull(channel) || denyChannel(session.principal(), channel)) {
            session.send(RealtimeFrame.error(frame.id(),
                    CoreExceptionCode.FORBIDDEN.code(), "频道订阅被拒绝"));
            return;
        }
        if (session.channels().size() >= properties.getMaxChannelsPerSession()) {
            session.send(RealtimeFrame.error(frame.id(),
                    CoreExceptionCode.FORBIDDEN.code(), "订阅频道数超上限"));
            return;
        }
        registry.subscribe(session, channel.raw());
        session.send(new RealtimeFrame(FrameOp.SUBSCRIBED, frame.id(), null, 1,
                channel.raw(), null, null, null, null, null, null,
                System.currentTimeMillis(), null, false, null, null));
    }

    private void handleUnsubscribe(RealtimeSession session, RealtimeFrame frame) {
        if (requireAuthed(session, frame)) {
            return;
        }
        registry.unsubscribe(session, frame.channel());
        session.send(new RealtimeFrame(FrameOp.SUBSCRIBED, frame.id(), null, 1,
                frame.channel(), null, null, null, null, null, null,
                System.currentTimeMillis(), null, false, null, null));
    }

    private void handlePublish(RealtimeSession session, RealtimeFrame frame) {
        if (requireAuthed(session, frame)) {
            return;
        }
        ChannelKey channel = ChannelKey.parse(frame.channel());
        if (ObjectUtil.isNull(channel) || denyChannel(session.principal(), channel)) {
            session.send(RealtimeFrame.error(frame.id(),
                    CoreExceptionCode.FORBIDDEN.code(), "频道发布被拒绝"));
            return;
        }
        // PUBLISH → 频道内广播（服务端 MESSAGE 帧——messageId 框架生成）
        RealtimeFrame outbound = RealtimeFrame.message(
                ObjectUtil.isNull(frame.type()) ? "client.publish" : frame.type(),
                channel.raw(), IdUtil.fastSimpleUUID(), frame.payload());
        for (RealtimeSession target : registry.findByChannel(channel.raw())) {
            target.send(outbound);
        }
    }

    private void handlePing(RealtimeSession session, RealtimeFrame frame) {
        if (requireAuthed(session, frame)) {
            return;
        }
        RealtimePrincipal principal = session.principal();
        // Q8 第一层：心跳期 Token 生命周期检查（过期/登出/封禁 → kickout+关闭）
        if (!authenticator.checkAlive(principal)) {
            session.send(RealtimeFrame.message(WebsocketConstants.TYPE_AUTH_KICKOUT,
                    "USER:" + principal.tenantId() + ":" + principal.userId(),
                    IdUtil.fastSimpleUUID(), Map.of("reason", "token-expired")));
            session.close(WebsocketConstants.CLOSE_KICKED, "Token 失效");
            return;
        }
        session.send(RealtimeFrame.pong(frame.id()));
    }

    /**
     * 频道订阅拒绝判定（36 号 Q6 四规则的否定形态——调用方以
     * {@code if (denyChannel(...))} 拒绝路径读[评审：反转调用可读性]）。
     */
    private boolean denyChannel(RealtimePrincipal principal, ChannelKey channel) {
        return switch (channel.type()) {
            // 常量在前 equals（tenantId 解析保证非空——防御性反转消除 NPE 告警）
            case USER -> !principal.tenantId().equals(channel.tenantId())
                    || !String.valueOf(principal.userId()).equals(channel.target());
            case TENANT -> !principal.tenantId().equals(channel.tenantId());
            case PLATFORM -> !principal.hasPermission(WebsocketConstants.PERMISSION_PLATFORM_BROADCAST);
            case ROOM, DEVICE -> !channelAuthorizer.authorize(principal, channel);
        };
    }

    private boolean requireAuthed(RealtimeSession session, RealtimeFrame frame) {
        if (session.isAuthenticated()) {
            return false;
        }
        session.send(RealtimeFrame.error(frame.id(),
                CoreExceptionCode.UNAUTHORIZED.code(), "会话未认证"));
        return true;
    }

    private @Nullable String payloadString(@Nullable Object payload, String key) {
        if (payload instanceof Map<?, ?> map) {
            Object value = map.get(key);
            return ObjectUtil.isNull(value) ? null : String.valueOf(value);
        }
        return null;
    }

    @Override
    public void userEventTriggered(ChannelHandlerContext ctx, Object evt) throws Exception {
        // 空闲超时（外层 IdleStateHandler READER_IDLE 60s——P0-2 修复后
        // 认证窗口 Handler 已自移除，单一时间线；仅处理 READER_IDLE，
        // 未来引入 WRITER/ALL_IDLE 时不误杀[P2-5 防御分支]）
        if (evt instanceof IdleStateEvent idleEvent
                && idleEvent.state() == io.netty.handler.timeout.IdleState.READER_IDLE) {
            RealtimeSession session = RealtimeSessionRegistry.of(ctx.channel());
            if (ObjectUtil.isNotNull(session)) {
                log.info("[scorpio][websocket] 空闲超时断开: session={}", session.sessionId());
            }
            ctx.close();
            return;
        }
        super.userEventTriggered(ctx, evt);
    }

    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        // 连接建立即建会话（未认证态——AuthTimeout 窗口内等 CONNECT）；
        // 绑定在 channelActive 而非服务器 initChannel（连接生命周期事件的
        // 正确挂点——EmbeddedChannel 测试路径与真实服务器路径一致）
        RealtimeSession newSession = new RealtimeSession(IdUtil.fastSimpleUUID(), ctx.channel());
        RealtimeSessionRegistry.bind(ctx.channel(), newSession);
        registry.register(newSession);
        super.channelActive(ctx);
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        RealtimeSession session = RealtimeSessionRegistry.of(ctx.channel());
        if (ObjectUtil.isNotNull(session)) {
            registry.unregister(session);
            log.info("[scorpio][websocket] 连接断开: session={}", session.sessionId());
        }
        ctx.fireChannelInactive();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        log.warn("[scorpio][websocket] 连接异常: {}", cause.getMessage());
        ctx.close();
    }
}
