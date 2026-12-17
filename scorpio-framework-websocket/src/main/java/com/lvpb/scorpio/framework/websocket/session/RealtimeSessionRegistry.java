package com.lvpb.scorpio.framework.websocket.session;

import com.lvpb.scorpio.framework.websocket.auth.RealtimePrincipal;
import io.netty.channel.Channel;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 本地会话注册表：sessionId、频道、用户三份索引。
 *
 * <p>同一用户的认证接入、计数和摘掉最旧连接共用这一份用户键锁，所有连接走同一把锁。
 * 关闭动作由调用方在锁外执行。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class RealtimeSessionRegistry {

    private final Map<String, RealtimeSession> bySessionId = new ConcurrentHashMap<>();
    private final Map<String, Set<RealtimeSession>> byChannel = new ConcurrentHashMap<>();
    private final Map<String, Set<RealtimeSession>> byUser = new ConcurrentHashMap<>();
    private final Map<String, Object> userLocks = new ConcurrentHashMap<>();
    private final Set<String> unauthenticatedIds = ConcurrentHashMap.newKeySet();
    private final Object admissionLock = new Object();

    /**
     * 登记一条尚未认证的连接。超过上限时不进入索引。
     *
     * @param session 会话
     * @param limit   未认证连接上限，0 表示不限制
     * @return true 已登记
     */
    public boolean tryAdmitUnauthenticated(RealtimeSession session, int limit) {
        synchronized (admissionLock) {
            if (limit > 0 && unauthenticatedIds.size() >= limit) {
                return false;
            }
            bySessionId.put(session.sessionId(), session);
            unauthenticatedIds.add(session.sessionId());
            return true;
        }
    }

    /**
     * 在该用户的锁内完成认证挂接。超过每用户上限时，把最旧的会话从索引摘下并返回，由调用方关闭。
     *
     * @param session 当前会话，须已登记
     * @param principal 认证主体
     * @param limit 每用户连接上限，0 表示不限制
     * @return 需要关闭的会话（含可能被挤掉的当前会话）
     */
    public List<RealtimeSession> bindAuthenticated(RealtimeSession session, RealtimePrincipal principal, int limit) {
        Object lock = lockFor(principal.tenantId(), principal.userId());
        List<RealtimeSession> evicted = new ArrayList<>();
        synchronized (lock) {
            unauthenticatedIds.remove(session.sessionId());
            session.authorize(principal);
            byUser.computeIfAbsent(userKey(principal), key -> new CopyOnWriteArraySet<>()).add(session);
            if (limit > 0) {
                Set<RealtimeSession> sessions = byUser.get(userKey(principal));
                while (Objects.nonNull(sessions) && sessions.size() > limit) {
                    RealtimeSession oldest = oldest(sessions);
                    if (Objects.isNull(oldest)) {
                        break;
                    }
                    detach(oldest);
                    evicted.add(oldest);
                }
            }
        }
        return List.copyOf(evicted);
    }

    /**
     * 从三份索引摘掉该用户的全部会话，并返回被摘下的清单。调用方负责发帧和关闭。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @return 被摘下的会话
     */
    public List<RealtimeSession> detachUser(Long tenantId, Long userId) {
        Object lock = lockFor(tenantId, userId);
        synchronized (lock) {
            List<RealtimeSession> sessions = List.copyOf(findByUser(tenantId, userId));
            for (RealtimeSession session : sessions) {
                detach(session);
            }
            return sessions;
        }
    }

    /**
     * 断连清理。已摘掉的会话再调一次也安全。
     *
     * @param session 会话
     */
    public void unregister(RealtimeSession session) {
        if (Objects.isNull(session)) {
            return;
        }
        RealtimePrincipal principal = session.principal();
        if (Objects.isNull(principal)) {
            detach(session);
            return;
        }
        synchronized (lockFor(principal.tenantId(), principal.userId())) {
            detach(session);
        }
    }

    /**
     * 订阅频道。
     *
     * @param session    会话
     * @param channelKey 频道 key
     * @return true 新订阅
     */
    public boolean subscribe(RealtimeSession session, String channelKey) {
        if (Objects.isNull(channelKey) || channelKey.isEmpty()) {
            return false;
        }
        boolean added = session.subscribe(channelKey);
        if (added) {
            byChannel.computeIfAbsent(channelKey, key -> new CopyOnWriteArraySet<>()).add(session);
        }
        return added;
    }

    /**
     * 退订频道，并在集合变空时删掉索引项。
     *
     * @param session    会话
     * @param channelKey 频道 key
     * @return true 原来订过
     */
    public boolean unsubscribe(RealtimeSession session, String channelKey) {
        if (Objects.isNull(channelKey)) {
            return false;
        }
        boolean removed = session.unsubscribe(channelKey);
        if (removed) {
            byChannel.computeIfPresent(channelKey, (key, sessions) -> {
                sessions.remove(session);
                return sessions.isEmpty() ? null : sessions;
            });
        }
        return removed;
    }

    /**
     * 按会话标识查找。
     *
     * @param sessionId 会话标识
     * @return 会话，不存在时为 null
     */
    public @Nullable RealtimeSession findBySessionId(String sessionId) {
        return bySessionId.get(sessionId);
    }

    /**
     * 频道订阅者快照。
     *
     * @param channelKey 频道 key
     * @return 会话，无订阅时为空列表
     */
    public Collection<RealtimeSession> findByChannel(String channelKey) {
        Set<RealtimeSession> sessions = byChannel.get(channelKey);
        return Objects.isNull(sessions) ? List.of() : List.copyOf(sessions);
    }

    /**
     * 用户会话快照。
     *
     * @param tenantId 租户
     * @param userId   用户
     * @return 会话，没有时为空列表
     */
    public Collection<RealtimeSession> findByUser(Long tenantId, Long userId) {
        Set<RealtimeSession> sessions = byUser.get(userKey(tenantId, userId));
        return Objects.isNull(sessions) ? List.of() : List.copyOf(sessions);
    }

    /**
     * 全部会话快照。
     *
     * @return 会话
     */
    public Collection<RealtimeSession> all() {
        return List.copyOf(bySessionId.values());
    }

    /**
     * 本节点会话数，含尚未认证的连接。
     *
     * @return 数量
     */
    public int size() {
        return bySessionId.size();
    }

    /**
     * 尚未认证的连接数。
     *
     * @return 数量
     */
    public int unauthenticatedSize() {
        return unauthenticatedIds.size();
    }

    /**
     * 从 Channel 属性取出会话。
     *
     * @param channel Netty 通道
     * @return 会话，未绑定则为 null
     */
    public static @Nullable RealtimeSession of(Channel channel) {
        return channel.attr(SESSION_ATTR).get();
    }

    /**
     * 把会话绑到 Channel 属性。
     *
     * @param channel Netty 通道
     * @param session 会话
     */
    public static void bind(Channel channel, RealtimeSession session) {
        channel.attr(SESSION_ATTR).set(session);
    }

    /**
     * Channel 上的会话属性键。
     */
    public static final io.netty.util.AttributeKey<RealtimeSession> SESSION_ATTR =
            io.netty.util.AttributeKey.valueOf("scorpio.ws.session");

    private void detach(RealtimeSession session) {
        bySessionId.remove(session.sessionId(), session);
        unauthenticatedIds.remove(session.sessionId());
        RealtimePrincipal principal = session.principal();
        if (Objects.nonNull(principal)) {
            byUser.computeIfPresent(userKey(principal), (key, sessions) -> {
                sessions.remove(session);
                return sessions.isEmpty() ? null : sessions;
            });
        }
        for (String channelKey : session.channels()) {
            byChannel.computeIfPresent(channelKey, (key, sessions) -> {
                sessions.remove(session);
                return sessions.isEmpty() ? null : sessions;
            });
        }
    }

    private Object lockFor(Long tenantId, Long userId) {
        return userLocks.computeIfAbsent(userKey(tenantId, userId), key -> new Object());
    }

    private static RealtimeSession oldest(Set<RealtimeSession> sessions) {
        return sessions.stream()
                .min(Comparator.comparingLong(RealtimeSession::lastActivity))
                .orElse(null);
    }

    private static String userKey(RealtimePrincipal principal) {
        return userKey(principal.tenantId(), principal.userId());
    }

    private static String userKey(Long tenantId, Long userId) {
        return tenantId + ":" + userId;
    }
}
