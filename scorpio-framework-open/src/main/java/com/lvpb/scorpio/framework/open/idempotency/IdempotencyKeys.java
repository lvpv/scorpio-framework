package com.lvpb.scorpio.framework.open.idempotency;

import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

/**
 * 幂等键与快照裁决（纯函数——作用域含 appId、方法、路由）。
 *
 * @author lvpb
 */
public final class IdempotencyKeys {

    private IdempotencyKeys() {
    }

    /**
     * 快照裁决。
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
     * 已有快照摘要与本次请求体摘要的裁决。
     *
     * @param storedDigest  快照中的请求体摘要；null 表示还没有快照
     * @param requestDigest 本次请求体摘要
     * @return 执行 / 回放 / 冲突
     */
    public static Decision decide(@Nullable String storedDigest, String requestDigest) {
        if (storedDigest == null) {
            return Decision.EXECUTE;
        }
        if (storedDigest.equals(requestDigest)) {
            return Decision.REPLAY;
        }
        return Decision.CONFLICT;
    }

    private static String sha256(String rawKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawKey.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", ex);
        }
    }
}
