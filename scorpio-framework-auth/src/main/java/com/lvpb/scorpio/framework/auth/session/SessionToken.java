package com.lvpb.scorpio.framework.auth.session;

import org.jspecify.annotations.Nullable;

/**
 * 会话打开结果：token / userId / 条件 tenantId / 可选 payload。
 *
 * @param tokenValue Sa-Token 签发的 token
 * @param userId     用户 ID
 * @param tenantId   租户 ID（单租户语义关闭时可为 null）
 * @param payload    业务扩展载荷
 */
public record SessionToken(
        String tokenValue,
        Long userId,
        @Nullable Long tenantId,
        @Nullable Object payload) {
}
