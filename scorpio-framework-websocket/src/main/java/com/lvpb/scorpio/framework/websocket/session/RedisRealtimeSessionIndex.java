package com.lvpb.scorpio.framework.websocket.session;

import com.lvpb.scorpio.framework.websocket.constant.WebsocketConstants;
import org.redisson.api.RSet;
import org.redisson.api.RedissonClient;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Redis 会话索引。成员格式 {@code nodeId:sessionId}。
 *
 * @author lvpb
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
        this.ttl = ttl == null || ttl.isZero() || ttl.isNegative()
                ? Duration.ofHours(24) : ttl;
    }

    @Override
    public void register(Long tenantId, Long userId, String sessionId) {
        if (tenantId == null || userId == null || sessionId == null || sessionId.isBlank()) {
            return;
        }
        RSet<String> set = setOf(tenantId, userId);
        set.add(member(sessionId));
        set.expire(ttl);
    }

    @Override
    public void unregister(Long tenantId, Long userId, String sessionId) {
        if (tenantId == null || userId == null || sessionId == null) {
            return;
        }
        RSet<String> set = setOf(tenantId, userId);
        set.remove(member(sessionId));
        if (set.isEmpty()) {
            set.delete();
        }
    }

    @Override
    public Set<String> nodesOf(Long tenantId, Long userId) {
        if (tenantId == null || userId == null) {
            return Set.of();
        }
        Set<String> nodes = new LinkedHashSet<>();
        for (String member : setOf(tenantId, userId).readAll()) {
            parseNode(member).ifPresent(nodes::add);
        }
        return Set.copyOf(nodes);
    }

    @Override
    public Optional<String> nodeOf(Long tenantId, Long userId, String sessionId) {
        if (tenantId == null || userId == null || sessionId == null) {
            return Optional.empty();
        }
        String expectedSuffix = ":" + sessionId;
        for (String member : setOf(tenantId, userId).readAll()) {
            if (member != null && member.endsWith(expectedSuffix)) {
                return parseNode(member);
            }
        }
        return Optional.empty();
    }

    @Override
    public void clearUser(Long tenantId, Long userId) {
        if (tenantId == null || userId == null) {
            return;
        }
        setOf(tenantId, userId).delete();
    }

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
        if (member == null) {
            return Optional.empty();
        }
        int colon = member.indexOf(':');
        if (colon <= 0) {
            return Optional.empty();
        }
        return Optional.of(member.substring(0, colon));
    }
}
