package com.lvpb.scorpio.framework.auth.spi.user;

import com.lvpb.scorpio.framework.core.enums.EnableStatus;
import org.jspecify.annotations.Nullable;

/**
 * 登录用户信息（17 号规格 Q-A03——AuthProvider 的数据载体）
 *
 * <p>登录热路径的最小集（userId/username/password/status）——
 * 权限/租户上下文不在此对象（登录后经 findPermissions 按需或 Session 预载——
 * 避免热路径全量加载）。</p>
 *
 * @param userId   用户 ID（非 null）
 * @param username 登录名（非 null）
 * @param password 密码（存储哈希；登录校验用——session 档预载时可 null）
 * @param status   用户状态码（null 视为 {@link EnableStatus#ENABLED}）
 */
public record AuthUser(
        Long userId,
        String username,
        @Nullable String password,
        @Nullable String status) {

    /**
     * 便捷工厂。
     *
     * @param userId   用户 ID
     * @param username 登录名
     * @param password 密码（存储哈希）
     * @return 用户信息
     */
    public static AuthUser of(Long userId, String username, String password) {
        return new AuthUser(userId, username, password, null);
    }

    /**
     * 是否禁用（null / 空视为启用）。
     *
     * @return true 表示已禁用
     */
    public boolean isDisabled() {
        return EnableStatus.fromCode(status).isDisabled();
    }
}
