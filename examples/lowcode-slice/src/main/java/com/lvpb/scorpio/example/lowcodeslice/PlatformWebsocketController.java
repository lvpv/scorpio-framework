package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.websocket.router.RealtimeRouter;
import com.lvpb.scorpio.framework.websocket.server.NettyRealtimeServer;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 websocket 探针：Netty 通道已启动。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@RestController
@RequestMapping("/platform/websocket")
public class PlatformWebsocketController {

    private final NettyRealtimeServer nettyRealtimeServer;
    private final RealtimeRouter realtimeRouter;

    public PlatformWebsocketController(NettyRealtimeServer nettyRealtimeServer,
                                       RealtimeRouter realtimeRouter) {
        this.nettyRealtimeServer = nettyRealtimeServer;
        this.realtimeRouter = realtimeRouter;
    }

    @GetMapping("/probe")
    public ActionResult<Map<String, Object>> probe() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("running", nettyRealtimeServer.isRunning());
        body.put("router", realtimeRouter.mode());
        body.put("ok", nettyRealtimeServer.isRunning());
        return ActionResult.success(body);
    }
}
