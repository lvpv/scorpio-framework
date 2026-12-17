package com.lvpb.scorpio.framework.websocket.session;

import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import org.redisson.api.RSet;
import org.redisson.api.RedissonClient;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Redis 会话索引。成员格式 {@code nodeId:sessionId}。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class RedisRealtimeSessionIndex implements RealtimeSessionIndex {

    private final RedissonClient redisson;
    private final String nodeId;
    private final Duration ttl;

    /**
     * @param redisson Redisson
     * @param nodeId   本节点
     * @param ttl      索引键 TTL；登记时刷新
     */
    public RedisRealtimeSessionIndex(RedissonClient redisson, String nodeId, Duration ttl) {
        this.redisson = redisson;
        this.nodeId = nodeId;
        this.ttl = Objects.isNull(ttl) || ttl.isZero() || ttl.isNegative()
                ? Duration.ofHours(24) : ttl;
    }

    /**
     * 注册。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @param sessionId 会话标识
     */
    @Override
    public void register(Long tenantId, Long userId, String sessionId) {
        if (Objects.isNull(tenantId) || Objects.isNull(userId) || !StringUtils.hasText(sessionId)) {
            return;
        }
        RSet<String> set = setOf(tenantId, userId);
        set.add(member(sessionId));
        set.expire(ttl);
    }

    /**
     * unregister。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @param sessionId 会话标识
     */
    @Override
    public void unregister(Long tenantId, Long userId, String sessionId) {
        if (Objects.isNull(tenantId) || Objects.isNull(userId) || Objects.isNull(sessionId)) {
            return;
        }
        RSet<String> set = setOf(tenantId, userId);
        set.remove(member(sessionId));
        if (set.isEmpty()) {
            set.delete();
        }
    }

    /**
     * 返回当前在线节点。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @return 结果
     */
    @Override
    public Set<String> nodesOf(Long tenantId, Long userId) {
        if (Objects.isNull(tenantId) || Objects.isNull(userId)) {
            return Set.of();
        }
        Set<String> nodes = new LinkedHashSet<>();
        for (String member : setOf(tenantId, userId).readAll()) {
            parseNode(member).ifPresent(nodes::add);
        }
        return Set.copyOf(nodes);
    }

    /**
     * 返回节点。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     * @param sessionId 会话标识
     * @return 结果
     */
    @Override
    public Optional<String> nodeOf(Long tenantId, Long userId, String sessionId) {
        if (Objects.isNull(tenantId) || Objects.isNull(userId) || Objects.isNull(sessionId)) {
            return Optional.empty();
        }
        String expectedSuffix = ":" + sessionId;
        for (String member : setOf(tenantId, userId).readAll()) {
            if (Objects.nonNull(member) && member.endsWith(expectedSuffix)) {
                return parseNode(member);
            }
        }
        return Optional.empty();
    }

    /**
     * clear用户。
     *
     * @param tenantId 租户标识
     * @param userId 用户标识
     */
    @Override
    public void clearUser(Long tenantId, Long userId) {
        if (Objects.isNull(tenantId) || Objects.isNull(userId)) {
            return;
        }
        setOf(tenantId, userId).delete();
    }

    /**
     * 返回节点标识。
     *
     * @return 文本
     */
    @Override
    public String nodeId() {
        return nodeId;
    }

    private RSet<String> setOf(Long tenantId, Long userId) {
        return redisson.getSet(WebsocketConstants.SESSION_INDEX_PREFIX + tenantId + ":" + userId);
    }

    private String member(String sessionId) {
        return nodeId + ":" + sessionId;
    }

    private static Optional<String> parseNode(String member) {
        if (Objects.isNull(member)) {
            return Optional.empty();
        }
        int colon = member.indexOf(':');
        if (colon <= 0) {
            return Optional.empty();
        }
        return Optional.of(member.substring(0, colon));
    }
}
