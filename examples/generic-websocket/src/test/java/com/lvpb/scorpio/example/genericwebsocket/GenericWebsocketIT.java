package com.lvpb.scorpio.example.genericwebsocket;

import static org.assertj.core.api.Assertions.assertThat;

import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.server.NettyRealtimeServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 通用 websocket：Netty 服务器启动 + 本地路由。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@SpringBootTest
class GenericWebsocketIT {

    @Autowired
    private NettyRealtimeServer nettyRealtimeServer;

    @Autowired
    private RealtimeRouter realtimeRouter;

    /** SmartLifecycle 已启动；路由在位（local 或 redis） */
    @Test
    void nettyServerRunningWithRouter() {
        assertThat(nettyRealtimeServer.isRunning()).isTrue();
        assertThat(realtimeRouter.mode()).isIn("local", "redis");
    }
}
