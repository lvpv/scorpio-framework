package com.lvpb.scorpio.framework.websocket.router;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;

/**
 * 本地路由器（36 号 Q7——默认实现，单实例形态）。
 *
 * <p><b>S-Degrade 家族</b>：cache 缺席时的降级形态——推送只达本节点
 * 会话（跨实例部署下其他节点的会话不可达）。宪法预裁：本地路由默认。
 * 全部内存判定零外部依赖。</p>
 *
 * @author lvpb
 */
public class LocalRealtimeRouter implements RealtimeRouter {

    private final RealtimeSessionRegistry registry;

    /**
     * 构造注入。
     *
     * @param registry 会话注册表
     */
    public LocalRealtimeRouter(RealtimeSessionRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void routeToSession(Long tenantId, Long userId, String sessionId, RealtimeFrame frame) {
        if (ObjectUtil.isNotNull(sessionId)) {
            RealtimeSession session = registry.findBySessionId(sessionId);
            if (ObjectUtil.isNotNull(session)) {
                session.send(frame);
            }
            return;
        }
        for (RealtimeSession session : registry.findByUser(tenantId, userId)) {
            session.send(frame);
        }
    }

    @Override
    public void routeToChannel(String channelKey, RealtimeFrame frame) {
        for (RealtimeSession session : registry.findByChannel(channelKey)) {
            session.send(frame);
        }
    }

    @Override
    public String mode() {
        return "local";
    }
}
