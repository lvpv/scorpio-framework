package com.lvpb.scorpio.framework.websocket.router;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import com.lvpb.scorpio.framework.websocket.protocol.RealtimeFrame;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSession;
import com.lvpb.scorpio.framework.websocket.session.RealtimeSessionRegistry;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;

import java.util.List;

/**
 * Redis 路由器（36 号 Q7——cache 在场的跨实例路由，S-Degrade 反向升级）。
 *
 * <p><b>路由链</b>：定向推送 → 本节点直投（本地命中优先）；本地未命中
 * → 广播主题发布（全节点收——各自查本地会话表投递，非目标节点静默
 * 丢弃）。<b>节点通道 vs 广播</b>：首期以广播主题承载全部跨节点路由
 * （节点定向需会话索引维护[注册/续期/清理三链]——广播免索引，代价是
 * 非目标节点的一次空查；连接规模中等时广播更简单可靠，索引优化登记
 * 记录项）。</p>
 *
 * <p><b>消息协议</b>：路由信封 JSON（tenantId/userId/sessionId/channel/
 * frame 序列化）——全节点可解析的通用形态。</p>
 *
 * @author lvpb
 */
@Slf4j
public class RedisRealtimeRouter implements RealtimeRouter {

    private final RealtimeSessionRegistry registry;
    private final RTopic broadcastTopic;
    private final String nodeId;
    // 跨节点发布失败计数（可观测——广播失效面暴露）
    private final java.util.concurrent.atomic.AtomicLong publishFailures =
            new java.util.concurrent.atomic.AtomicLong();

    /**
     * 构造注入（订阅广播主题——跨节点帧的接收端；redisson 仅构造期取
     * topic 后不再持有[评审：字段未用]——生命周期归容器管理，路由器
     * 不重复持有客户端引用）。
     *
     * @param registry 会话注册表
     * @param redisson Redisson 客户端（cache 传递在场——仅构造期使用）
     * @param nodeId   本节点标识（广播回环丢弃锚）
     */
    public RedisRealtimeRouter(RealtimeSessionRegistry registry, RedissonClient redisson, String nodeId) {
        this.registry = registry;
        this.nodeId = nodeId;
        this.broadcastTopic = redisson.getTopic(WebsocketConstants.ROUTE_BROADCAST_CHANNEL);
        this.broadcastTopic.addListener(String.class, (channel, message) ->
                onBroadcast(message));
        log.info("[scorpio][websocket] Redis 路由已就绪: node={} topic={}",
                nodeId, WebsocketConstants.ROUTE_BROADCAST_CHANNEL);
    }

    @Override
    public void routeToSession(Long tenantId, Long userId, String sessionId, RealtimeFrame frame) {
        // P1-20 修复：sessionId 精确定向本地优先，user 维度恒广播——
        // 此前 user 推送本地有任一会话即短路跳过广播，同一用户多端分布多实例时
        // 其他节点会话永远收不到（routeToChannel 同款恒广播形态对齐）
        if (ObjectUtil.isNotNull(sessionId)) {
            RealtimeSession session = registry.findBySessionId(sessionId);
            if (ObjectUtil.isNotNull(session)) {
                session.send(frame);
                return;
            }
            // 本地未命中 → 跨节点广播（fromNode 锚定发布方[双投修复：回环丢弃
            // 靠此字段——发布方收到自己发的广播直接丢弃，不二次投递本地]）
            publish(RouteEnvelope.session(nodeId, tenantId, userId, sessionId, frame));
            return;
        }
        for (RealtimeSession session : List.copyOf(registry.findByUser(tenantId, userId))) {
            session.send(frame);
        }
        publish(RouteEnvelope.session(nodeId, tenantId, userId, null, frame));
    }

    @Override
    public void routeToChannel(String channelKey, RealtimeFrame frame) {
        // 频道推送恒广播（多节点可能有订阅者——本地投+跨节点发布；
        // fromNode 锚定防本节点收到自己广播后双投）
        for (RealtimeSession session : registry.findByChannel(channelKey)) {
            session.send(frame);
        }
        publish(RouteEnvelope.channel(nodeId, channelKey, frame));
    }

    @Override
    public String mode() {
        return "redis";
    }

    /**
     * 广播接收（其他节点发布的路由信封——查本地会话表投递）。
     */
    private void onBroadcast(String message) {
        try {
            RouteEnvelope envelope = JsonUtils.fromJson(message, RouteEnvelope.class);
            if (ObjectUtil.isNull(envelope)) {
                return;
            }
            if (nodeId.equals(envelope.fromNode())) {
                return; // 回环丢弃（本节点已本地投递过）
            }
            if (ObjectUtil.isNotNull(envelope.channel())) {
                for (RealtimeSession session : registry.findByChannel(envelope.channel())) {
                    session.send(envelope.frame());
                }
            } else if (ObjectUtil.isNotNull(envelope.userId())) {
                if (ObjectUtil.isNotNull(envelope.sessionId())) {
                    RealtimeSession session = registry.findBySessionId(envelope.sessionId());
                    if (ObjectUtil.isNotNull(session)) {
                        session.send(envelope.frame());
                    }
                } else {
                    for (RealtimeSession session : registry.findByUser(
                            envelope.tenantId(), envelope.userId())) {
                        session.send(envelope.frame());
                    }
                }
            }
        } catch (Exception e) {
            log.warn("[scorpio][websocket] 路由信封解析失败（丢弃）: {}", e.getMessage());
        }
    }

    private void publish(RouteEnvelope envelope) {
        try {
            broadcastTopic.publish(JsonUtils.toJson(envelope));
        } catch (Exception e) {
            // 41 号遗留⑥（三B-P2）：广播失败与底座缺席降级不对称——cache 缺席
            // 降级有 WARN 自知（装配期 97 行），而 Redis 在场时 publish 失败
            // （网络抖动/主从切换）原仅 WARN 一行静默降级为"只达本节点"，
            // 运维无法感知跨节点投递面失效。升 ERROR+计数暴露（对齐底座缺席
            // 的可观测级别），并回退本地投递（envelope 目标在本节点的部分
            // 仍然尽力送达——降级语义与 LocalRouter 同构而非直接丢弃）。
            log.error("[scorpio][websocket] 跨节点路由发布失败（降级仅本节点可达）: {}", e.getMessage());
            publishFailures.incrementAndGet();
            localFallback(envelope);
        }
    }

    /**
     * 广播失败本地兜底（目标会话在本节点的仍送达——与底座缺席降级同构）。
     */
    private void localFallback(RouteEnvelope envelope) {
        try {
            if (ObjectUtil.isNotNull(envelope.channel())) {
                for (RealtimeSession session : registry.findByChannel(envelope.channel())) {
                    session.send(envelope.frame());
                }
            } else if (ObjectUtil.isNotNull(envelope.userId()) && ObjectUtil.isNull(envelope.sessionId())) {
                for (RealtimeSession session : registry.findByUser(
                        envelope.tenantId(), envelope.userId())) {
                    session.send(envelope.frame());
                }
            } else if (ObjectUtil.isNotNull(envelope.sessionId())) {
                RealtimeSession session = registry.findBySessionId(envelope.sessionId());
                if (ObjectUtil.isNotNull(session)) {
                    session.send(envelope.frame());
                }
            }
        } catch (Exception fallbackEx) {
            log.warn("[scorpio][websocket] 广播失败本地兜底异常（丢弃）: {}", fallbackEx.getMessage());
        }
    }

    /**
     * 路由信封（跨节点传输的包装——frame 序列化+路由锚；<b>fromNode 必填</b>
     * [双投修复：发布方锚——onBroadcast 靠此丢弃自己发的广播，否则
     * routeToChannel 本地投+广播回环再投=同帧双投]）。
     */
    record RouteEnvelope(
            String fromNode,
            Long tenantId,
            Long userId,
            String sessionId,
            String channel,
            RealtimeFrame frame) {

        static RouteEnvelope session(String fromNode, Long tenantId, Long userId,
                                     String sessionId, RealtimeFrame frame) {
            return new RouteEnvelope(fromNode, tenantId, userId, sessionId, null, frame);
        }

        static RouteEnvelope channel(String fromNode, String channelKey, RealtimeFrame frame) {
            return new RouteEnvelope(fromNode, null, null, null, channelKey, frame);
        }
    }
}
