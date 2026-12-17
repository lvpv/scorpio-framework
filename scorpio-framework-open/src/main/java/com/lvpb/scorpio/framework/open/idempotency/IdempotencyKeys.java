package com.lvpb.scorpio.framework.open.idempotency;

import com.lvpb.scorpio.framework.core.util.Digests;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Objects;

/**
 * 幂等键与快照判断。作用域包含 appId、方法和路由。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class IdempotencyKeys {

    private IdempotencyKeys() {
    }

    /**
     * 根据是否已有快照决定回放、冲突或首次执行。
     */
    public enum Decision {
        /** 无快照，执行业务 */
        EXECUTE,
        /** 请求体摘要一致，回放 */
        REPLAY,
        /** 同键不同请求体 */
        CONFLICT
    }

    /**
     * Redis 快照键。路由以原文进入键，避免两条路径共用一把锁。
     *
     * @param appId   已验签调用方
     * @param method  HTTP 方法
     * @param route   路由模式
     * @param rawKey  Idempotency-Key 原文
     * @return 快照键
     */
    public static String redisKey(String appId, String method, String route, String rawKey) {
        return OpenConstants.IDEMPOTENCY_KEY_PREFIX
                + appId + ":" + method.toUpperCase(Locale.ROOT) + ":" + route + ":" + sha256(rawKey);
    }

    /**
     * 比较已有快照摘要和本次请求体摘要。
     *
     * @param storedDigest  快照中的请求体摘要；null 表示还没有快照
     * @param requestDigest 本次请求体摘要
     * @return 执行 / 回放 / 冲突
     */
    public static Decision decide(@Nullable String storedDigest, String requestDigest) {
        if (Objects.isNull(storedDigest)) {
            return Decision.EXECUTE;
        }
        if (storedDigest.equals(requestDigest)) {
            return Decision.REPLAY;
        }
        return Decision.CONFLICT;
    }

    private static String sha256(String rawKey) {
        return Digests.sha256(rawKey);
    }
}
