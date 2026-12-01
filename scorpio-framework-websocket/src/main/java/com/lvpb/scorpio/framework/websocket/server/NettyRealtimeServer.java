package com.lvpb.scorpio.framework.websocket.server;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.websocket.auth.RealtimeAuthenticator;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.*;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.websocketx.WebSocketServerProtocolHandler;
import io.netty.handler.timeout.IdleStateHandler;
import io.netty.util.concurrent.DefaultThreadFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;

/**
 * Netty 实时服务器（36 号 Q2——独立端口 18081，SmartLifecycle 托管启停）。
 *
 * <p><b>Pipeline 十一层</b>（对照卡 5.3）：HttpServerCodec →
 * HttpObjectAggregator → WebSocketServerProtocolHandler（握手+关闭帧）→
 * IdleStateHandler（读空闲 60s）→ AuthTimeoutHandler（首帧窗口 5s）→
 * RateLimitHandler → RealtimeDispatcher（帧语义路由）。
 * <b>线程模型</b>：Boss 1 + Worker CPU 核（Netty 惯例）；DefaultThreadFactory
 * 命名 scorpio-ws-boss/worker；event loop 零阻塞（Dispatcher 内全部
 * 内存 fast-path 判定）。</p>
 *
 * <p><b>连接生命周期</b>：channelActive 建会话绑 Channel → AuthTimeout
 * 窗口内 CONNECT → 心跳治理 → channelInactive 三索引清理。</p>
 *
 * @author lvpb
 */
@Slf4j
public class NettyRealtimeServer implements SmartLifecycle {

    private final ScorpioWebsocketProperties properties;
    private final RealtimeAuthenticator authenticator;
    private final ChannelAuthorizer channelAuthorizer;
    private final RealtimeSessionRegistry registry;

    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel serverChannel;
    private volatile boolean running;

    /**
     * 构造注入。
     *
     * @param properties         配置面
     * @param authenticator      认证器（启动防线保证非空）
     * @param channelAuthorizer  频道授权器（缺省 DENY_ALL）
     * @param registry           会话注册表
     */
    public NettyRealtimeServer(ScorpioWebsocketProperties properties,
                               RealtimeAuthenticator authenticator,
                               ChannelAuthorizer channelAuthorizer,
                               RealtimeSessionRegistry registry) {
        this.properties = properties;
        this.authenticator = authenticator;
        this.channelAuthorizer = channelAuthorizer;
        this.registry = registry;
    }

    @Override
    public void start() {
        // Netty 4.2 IoHandler 形态（NioEventLoopGroup 已 @Deprecated——
        // MultiThreadIoEventLoopGroup + NioIoHandler.newFactory() 是 4.2 官方
        // 迁移路径[用户指正+反编译实证：NioServerSocketChannel 类未废弃，
        // 仅 (SelectorProvider, InternetProtocolFamily) 构造废弃——无参形态安全]）
        bossGroup = new MultiThreadIoEventLoopGroup(1,
                new DefaultThreadFactory("scorpio-ws-boss"), NioIoHandler.newFactory());
        workerGroup = new MultiThreadIoEventLoopGroup(
                Runtime.getRuntime().availableProcessors(),
                new DefaultThreadFactory("scorpio-ws-worker"), NioIoHandler.newFactory());
        ServerBootstrap bootstrap = new ServerBootstrap()
                .group(bossGroup, workerGroup)
                .channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.SO_REUSEADDR, true)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline()
                                .addLast(new HttpServerCodec())
                                .addLast(new HttpObjectAggregator(65536))
                                .addLast(new WebSocketServerProtocolHandler(
                                        properties.getPath(), null, true,
                                        (int) properties.getMaxFrameSize()))
                                // 分片帧聚合（遗漏补齐：WS 协议允许客户端把一条消息拆多个
                                // continuation frame 发送——大 payload[接近 64KB 上限]时触发；
                                // 缺本层时半包 JSON 解析必败。对照卡 5.3 原有此层，批 2 实现遗漏）
                                .addLast(new io.netty.handler.codec.http.websocketx.WebSocketFrameAggregator(
                                        properties.getMaxFrameSize()))
                                .addLast(new IdleStateHandler(
                                        properties.getIdleTimeout().toMillis(),
                                        0, 0, java.util.concurrent.TimeUnit.MILLISECONDS))
                                .addLast(new AuthTimeoutHandler(properties.getAuthTimeout()))
                                .addLast(new RateLimitHandler(properties))
                                .addLast(new RealtimeDispatcher(authenticator,
                                        channelAuthorizer, registry, properties));
                        // 连接生命周期（会话建立）由 Dispatcher.channelActive 统一处理
                        // （真实服务器与 EmbeddedChannel 测试同路径）
                    }
                });
        try {
            serverChannel = bootstrap.bind(properties.getPort()).syncUninterruptibly().channel();
            running = true;
            log.info("[scorpio][websocket] Netty 实时服务器已启动: port={} path={}",
                    properties.getPort(), properties.getPath());
        } catch (Exception e) {
            shutdownGroups();
            throw new IllegalStateException("WebSocket 端口绑定失败: " + properties.getPort(), e);
        }
    }

    @Override
    public void stop() {
        running = false;
        // P2-7：关闭等待完成（close 异步——不等待则 stop 返回时端口可能还占着，
        // 快速重启场景 bind 冲突；graceful 关闭带 2s 静默上限防停机挂死）
        if (ObjectUtil.isNotNull(serverChannel)) {
            serverChannel.close().awaitUninterruptibly(2000);
        }
        // 广播关闭帧给全部本地会话
        for (RealtimeSession session : registry.all()) {
            session.close(1001, "服务器关闭");
        }
        shutdownGroups();
        log.info("[scorpio][websocket] Netty 实时服务器已停止");
    }

    private void shutdownGroups() {
        // 41 号遗留⑥（三A-P2）：shutdownGracefully 只提交任务不等待完成——
        // stop() 返回时事件循环可能仍在处理在途帧，进程随即退出时 close 帧
        // 广播到一半被截断。await 有界等待（与静默上限同款 2s，不会挂死停机）
        if (ObjectUtil.isNotNull(bossGroup)) {
            bossGroup.shutdownGracefully(0, 2000, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .awaitUninterruptibly(2000, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
        if (ObjectUtil.isNotNull(workerGroup)) {
            workerGroup.shutdownGracefully(0, 2000, java.util.concurrent.TimeUnit.MILLISECONDS)
                    .awaitUninterruptibly(2000, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        // 靠后于 MVC（datasource 先例同款——先有 HTTP 健康再有 WS）
        return SmartLifecycle.DEFAULT_PHASE - 100;
    }
}
