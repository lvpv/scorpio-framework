package com.lvpb.scorpio.framework.websocket.server;

import com.lvpb.scorpio.framework.websocket.WsFixture;
import com.lvpb.scorpio.framework.websocket.channel.ChannelAuthorizer;
import com.lvpb.scorpio.framework.websocket.config.ScorpioWebsocketProperties;
import com.lvpb.scorpio.framework.websocket.observe.WebsocketMetrics;
import com.lvpb.scorpio.framework.websocket.router.LocalRealtimeRouter;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 监听地址使用配置的 host，而不是只 bind 端口。
 */
class NettyRealtimeServerBindTest {

    @Test
    void bindsConfiguredLoopbackHost() {
        ScorpioWebsocketProperties properties = WsFixture.properties();
        properties.setHost("127.0.0.1");
        properties.setPort(0);
        properties.setLowWaterMark(1024);
        properties.setHighWaterMark(4096);
        WebsocketMetrics metrics = new WebsocketMetrics();
        RealtimeSessionRegistry registry = new RealtimeSessionRegistry();
        NettyRealtimeServer server = new NettyRealtimeServer(
                properties,
                WsFixture.allow(WsFixture.user(1, 1)),
                ChannelAuthorizer.DENY_ALL,
                registry,
                new LocalRealtimeRouter(registry, metrics),
                WsFixture.types(),
                metrics);
        server.start();
        try {
            assertThat(server.isRunning()).isTrue();
            InetSocketAddress address = (InetSocketAddress) server.localAddress();
            assertThat(address.getAddress().isLoopbackAddress()).isTrue();
            assertThat(address.getPort()).isPositive();
        } finally {
            server.stop();
        }
    }
}
