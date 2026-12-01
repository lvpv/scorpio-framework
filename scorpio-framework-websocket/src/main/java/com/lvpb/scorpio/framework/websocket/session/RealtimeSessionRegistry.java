package com.lvpb.scorpio.framework.websocket.session;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import io.netty.channel.Channel;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 本地会话注册表（36 号 Q5.9——sessionId → 会话 + 频道 → 会话集 + 用户 → 会话集）。
 *
 * <p><b>三索引</b>：sessionId（推送定向）/ channel（频道广播遍历）/
 * user（用户连接数治理——挤占语义[超 5 关最旧]与踢下线全量关闭）。
 * 全 ConcurrentHashMap/CopyOnWriteArraySet——跨线程（event loop 读 +
 * 推送执行器写）安全。断连清理三索引同步移除。</p>
 *
 * @author lvpb
 */
public class RealtimeSessionRegistry {

    private final Map<String, RealtimeSession> bySessionId = new ConcurrentHashMap<>();
    private final Map<String, Set<RealtimeSession>> byChannel = new ConcurrentHashMap<>();
    private final Map<String, Set<RealtimeSession>> byUser = new ConcurrentHashMap<>();

    /**
     * 注册会话（连接建立时）。
     *
     * @param session 会话
     */
    public void register(RealtimeSession session) {
        bySessionId.put(session.sessionId(), session);
    }

    /**
     * 注销会话（断连时——三索引全清）。
     *
     * @param session 会话
     */
    public void unregister(RealtimeSession session) {
        bySessionId.remove(session.sessionId());
        for (String channelKey : session.channels()) {
            // P1-19 修复：computeIfPresent 原子化"移除成员+空集回收"——
            // 此前 get→remove→isEmpty→remove(key, value) 四步间，并发 subscribe
            // 的 computeIfAbsent 拿到同一 set 后 add，会被 remove(key, value)
            // 因值引用相同而整条删除——并发会话的订阅索引静默丢失且不自愈
            byChannel.computeIfPresent(channelKey, (k, sessions) -> {
                sessions.remove(session);
                return sessions.isEmpty() ? null : sessions;
            });
        }
        // 局部变量一次提取（评审：principal 二次调用可空告警——判空后即冻结引用）
        RealtimePrincipal principal = session.principal();
        if (ObjectUtil.isNotNull(principal)) {
            byUser.computeIfPresent(userKey(principal), (k, userSessions) -> {
                userSessions.remove(session);
                return userSessions.isEmpty() ? null : userSessions;
            });
        }
    }

    /**
     * 认证完成挂索引（principal 就绪时——用户索引在此建）。
     *
     * @param session 会话
     */
    public void attachPrincipal(RealtimeSession session) {
        RealtimePrincipal principal = session.principal();
        if (ObjectUtil.isNotNull(principal)) {
            byUser.computeIfAbsent(userKey(principal),
                    k -> new CopyOnWriteArraySet<>()).add(session);
        }
    }

    /**
     * 订阅频道（频道索引维护）。
     *
     * @param session    会话
     * @param channelKey 频道 key
     * @return true 新订阅（false=已订阅——幂等重入；调用方可用于
     *         SUBSCRIBED 回执与去重判定[Dispatcher 消费]）
     */
    public boolean subscribe(RealtimeSession session, String channelKey) {
        boolean added = session.subscribe(channelKey);
        if (added) {
            byChannel.computeIfAbsent(channelKey, k -> new CopyOnWriteArraySet<>()).add(session);
        }
        return added;
    }

    /**
     * 退订频道。
     *
     * @param session    会话
     * @param channelKey 频道 key
     * @return true 已退订（false=本未订阅；调用方可用于 UNSUBSCRIBED 回执
     *         判定与幂等语义[API 完整性保留——测试断言在消费]）
     */
    public boolean unsubscribe(RealtimeSession session, String channelKey) {
        boolean removed = session.unsubscribe(channelKey);
        if (removed) {
            Set<RealtimeSession> sessions = byChannel.get(channelKey);
            if (ObjectUtil.isNotNull(sessions)) {
                sessions.remove(session);
            }
        }
        return removed;
    }

    /**
     * 按会话标识查找。
     *
     * @param sessionId 会话标识
     * @return 会话（null=不存在）
     */
    public @Nullable RealtimeSession findBySessionId(String sessionId) {
        return bySessionId.get(sessionId);
    }

    /**
     * 频道订阅者（推送遍历目标）。
     *
     * @param channelKey 频道 key
     * @return 会话集（空集=无订阅）
     */
    public Collection<RealtimeSession> findByChannel(String channelKey) {
        Set<RealtimeSession> sessions = byChannel.get(channelKey);
        return ObjectUtil.isNull(sessions) ? List.of() : List.copyOf(sessions);
    }

    /**
     * 用户会话集（踢下线/连接数治理）。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @return 会话集
     */
    public Collection<RealtimeSession> findByUser(Long tenantId, Long userId) {
        Set<RealtimeSession> sessions = byUser.get(tenantId + ":" + userId);
        return ObjectUtil.isNull(sessions) ? List.of() : List.copyOf(sessions);
    }

    /**
     * 用户会话集（挤占——返回按活动时间升序，最旧在前）。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @return 排序后的会话清单
     */
    public List<RealtimeSession> findByUserOldestFirst(Long tenantId, Long userId) {
        List<RealtimeSession> sessions = new ArrayList<>(findByUser(tenantId, userId));
        sessions.sort((a, b) -> Long.compare(a.lastActivity(), b.lastActivity()));
        return sessions;
    }

    /**
     * 全部会话（指标与广播遍历）。
     *
     * @return 会话集
     */
    public Collection<RealtimeSession> all() {
        return List.copyOf(bySessionId.values());
    }

    /**
     * 本节点会话总数。
     *
     * @return 数量
     */
    public int size() {
        return bySessionId.size();
    }

    /**
     * 关联 Channel 查会话（Pipeline 回调内定位——attr 键）。
     *
     * @param channel Netty 通道
     * @return 会话（null=未建立）
     */
    public static @Nullable RealtimeSession of(Channel channel) {
        return channel.attr(SESSION_ATTR).get();
    }

    /**
     * 绑定会话到 Channel（连接建立时）。
     *
     * @param channel Netty 通道
     * @param session 会话
     */
    public static void bind(Channel channel, RealtimeSession session) {
        channel.attr(SESSION_ATTR).set(session);
    }

    /**
     * Channel attr 键（Netty AttributeKey）。
     */
    public static final io.netty.util.AttributeKey<RealtimeSession> SESSION_ATTR =
            io.netty.util.AttributeKey.valueOf("scorpio.ws.session");

    private static String userKey(RealtimePrincipal principal) {
        return principal.tenantId() + ":" + principal.userId();
    }
}
