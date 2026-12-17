package com.lvpb.scorpio.framework.auth.session;

import org.jspecify.annotations.Nullable;

/**
 * 会话打开结果：token 元数据 / userId / 条件 tenantId / 可选 payload。
 *
 * @param tokenValue       Sa-Token 签发的 token
 * @param tokenName        请求头名（当前生效配置）
 * @param tokenPrefix      前缀（当前生效配置；空串=无前缀）
 * @param expiresInSeconds 距过期剩余/签发寿命秒；-1 永不过期
 * @param userId           用户 ID
 * @param tenantId         租户 ID（单租户语义关闭时可为 null）
 * @param payload          业务扩展载荷
 *
 * @author lvpb
 * @since 2026-12-04
 */
public record SessionToken(
        String tokenValue,
        String tokenName,
        String tokenPrefix,
        long expiresInSeconds,
        Long userId,
        @Nullable Long tenantId,
        @Nullable Object payload) {
}
