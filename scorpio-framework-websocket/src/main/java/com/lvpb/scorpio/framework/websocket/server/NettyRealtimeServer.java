package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import com.lvpb.scorpio.framework.websocket.exception.WebsocketReason;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.push.RealtimeTypeRegistry;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.session.NoOpRealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionIndex;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.concurrent.DefaultThreadFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;
import org.springframework.util.StringUtils;

import java.net.SocketAddress;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Netty 实时服务器。独立端口，由 SmartLifecycle 启停。
 * 写缓冲水位按配置的字节数安装；不可写时暂停读，持续不可写则慢关闭。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class NettyRealtimeServer implements SmartLifecycle {

    private final ScorpioWebsocketProperties properties;
    private final RealtimeAuthenticator authenticator;
    private final ChannelAuthorizer channelAuthorizer;
    private final RealtimeSessionRegistry registry;
    private final RealtimeRouter router;
    private final RealtimeTypeRegistry types;
    private final WebsocketMetrics metrics;
    private final RealtimeSessionIndex sessionIndex;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;
    private volatile boolean running;

    /**
     * @param properties        配置
     * @param authenticator     认证器，调用方保证非空
     * @param channelAuthorizer 频道授权器
     * @param registry          会话注册表
     * @param router            路由器
     * @param types             类型表
     * @param metrics           指标
     */
    public NettyRealtimeServer(ScorpioWebsocketProperties properties,
                               RealtimeAuthenticator authenticator,
                               ChannelAuthorizer channelAuthorizer,
                               RealtimeSessionRegistry registry,
                               RealtimeRouter router,
                               RealtimeTypeRegistry types,
                               WebsocketMetrics metrics) {
        this(properties, authenticator, channelAuthorizer, registry, router, types, metrics,
                new NoOpRealtimeSessionIndex());
    }

    /**
     * @param properties        配置
     * @param authenticator     认证器
     * @param channelAuthorizer 频道授权器
     * @param registry          会话注册表
     * @param router            路由器
     * @param types             类型表
     * @param metrics           指标
     * @param sessionIndex      跨节点会话索引
     */
    public NettyRealtimeServer(ScorpioWebsocketProperties properties,
                               RealtimeAuthenticator authenticator,
                               ChannelAuthorizer channelAuthorizer,
                               RealtimeSessionRegistry registry,
                               RealtimeRouter router,
                               RealtimeTypeRegistry types,
                               WebsocketMetrics metrics,
                               RealtimeSessionIndex sessionIndex) {
        this.properties = properties;
        this.authenticator = authenticator;
        this.channelAuthorizer = Objects.isNull(channelAuthorizer)
                ? ChannelAuthorizer.DENY_ALL : channelAuthorizer;
        this.registry = registry;
        this.router = router;
        this.types = types;
        this.metrics = metrics;
        this.sessionIndex = Objects.isNull(sessionIndex) ? new NoOpRealtimeSessionIndex() : sessionIndex;
    }

    /**
     * 按生命周期启动。
     */
    @Override
    public void start() {
        int low = properties.getLowWaterMark();
        int high = properties.getHighWaterMark();
        if (low < 0 || high < low) {
            throw new FrameworkException(WebsocketReason.WEBSOCKET_CONFIG_INVALID,
                    "scorpio.websocket 写缓冲水位单位是字节，且必须满足 0 <= low <= high");
        }
        if (properties.getPort() < 0 || properties.getPort() > 65535) {
            throw new FrameworkException(WebsocketReason.WEBSOCKET_CONFIG_INVALID,
                    "scorpio.websocket.port 超出范围: " + properties.getPort());
        }
        String host = bindHost();
        bossGroup = new MultiThreadIoEventLoopGroup(1,
                new DefaultThreadFactory("scorpio-ws-boss"), NioIoHandler.newFactory());
        workerGroup = new MultiThreadIoEventLoopGroup(
                Runtime.getRuntime().availableProcessors(),
                new DefaultThreadFactory("scorpio-ws-worker"), NioIoHandler.newFactory());
        ServerBootstrap bootstrap = new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .option(ChannelOption.SO_REUSEADDR, true)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childOption(ChannelOption.WRITE_BUFFER_WATER_MARK, new WriteBufferWaterMark(low, high))
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel channel) {
                        int maxFrame = Math.max(properties.getMaxFrameSize(), 1);
                        OriginCheckHandler originCheck = new OriginCheckHandler(properties.getAllowedOrigins());
                        channel.pipeline()
                                .addLast(new BackpressureHandler(properties.getIdleTimeout(), metrics))
                                .addLast(new HttpServerCodec())
                                .addLast(new HttpObjectAggregator(maxFrame));
                        if (originCheck.enforced()) {
                            channel.pipeline().addLast(originCheck);
                        }
                        channel.pipeline()
                                .addLast(new WebSocketServerProtocolHandler(
                                        properties.getPath(), null, true, maxFrame))
                                .addLast(new WebSocketFrameAggregator(maxFrame))
                                .addLast(new IdleStateHandler(
                                        properties.getIdleTimeout().toMillis(), 0, 0, TimeUnit.MILLISECONDS))
                                .addLast(new AuthTimeoutHandler(properties.getAuthTimeout()))
                                .addLast(new RateLimitHandler(properties))
                                .addLast(new RealtimeDispatcher(
                                        authenticator, channelAuthorizer, registry, properties,
                                        router, types, metrics, sessionIndex));
                    }
                });
        try {
            serverChannel = bootstrap.bind(host, properties.getPort()).syncUninterruptibly().channel();
            running = true;
            log.info("[scorpio][websocket] Netty 实时服务器已启动: host={} port={} path={}",
                    host, properties.getPort(), properties.getPath());
        } catch (RuntimeException ex) {
            shutdownGroups();
            if (ex instanceof FrameworkException frameworkException) {
                throw frameworkException;
            }
            throw new FrameworkException(WebsocketReason.WEBSOCKET_CONFIG_INVALID,
                    "WebSocket 绑定失败: " + host + ":" + properties.getPort(), ex);
        }
    }

    /**
     * 按生命周期停止。
     */
    @Override
    public void stop() {
        if (!running && Objects.isNull(serverChannel) && Objects.isNull(bossGroup) && Objects.isNull(workerGroup)) {
            return;
        }
        running = false;
        if (Objects.nonNull(serverChannel)) {
            serverChannel.close().awaitUninterruptibly(2000);
            serverChannel = null;
        }
        for (RealtimeSession session : registry.all()) {
            session.close(1001, "服务器关闭");
        }
        shutdownGroups();
        log.info("[scorpio][websocket] Netty 实时服务器已停止");
    }

    /**
     * 实际监听地址。未启动时为 null。
     *
     * @return 监听地址
     */
    public SocketAddress localAddress() {
        return Objects.isNull(serverChannel) ? null : serverChannel.localAddress();
    }

    /**
     * 当前是否处于运行中。
     *
     * @return 是否满足
     */
    @Override
    public boolean isRunning() {
        return running;
    }

    /**
     * 返回生命周期阶段。
     *
     * @return 数值
     */
    @Override
    public int getPhase() {
        return SmartLifecycle.DEFAULT_PHASE - 100;
    }

    private String bindHost() {
        String host = properties.getHost();
        if (!StringUtils.hasText(host)) {
            return "0.0.0.0";
        }
        return host.trim();
    }

    private void shutdownGroups() {
        if (Objects.nonNull(bossGroup)) {
            bossGroup.shutdownGracefully(0, 2000, TimeUnit.MILLISECONDS)
                    .awaitUninterruptibly(2000, TimeUnit.MILLISECONDS);
            bossGroup = null;
        }
        if (Objects.nonNull(workerGroup)) {
            workerGroup.shutdownGracefully(0, 2000, TimeUnit.MILLISECONDS)
                    .awaitUninterruptibly(2000, TimeUnit.MILLISECONDS);
            workerGroup = null;
        }
    }
}
