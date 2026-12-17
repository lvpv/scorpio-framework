package com.lvpb.scorpio.framework.auth.spi.user;

import com.lvpb.scorpio.framework.core.enums.EnableStatus;
import org.jspecify.annotations.Nullable;

/**
 * 用户快照（{@link AuthProvider} 可选回源；非登录验密载体）。
 *
 * <p>验密所需 password 哈希等由 identity 自有模型承载，不必塞进 auth。</p>
 *
 * @param userId   用户 ID
 * @param username 登录名
 * @param status   启停落库码（{@link EnableStatus#getValue()}；null 视为启用）
 *
 * @author lvpb
 * @since 2026-12-02
 */
public record AuthUser(
        Long userId,
        String username,
        @Nullable Integer status) {

    /**
     * 用给定参数创建实例。
     *
     * @param userId 用户标识
     * @param username 用户名
     * @return 新的实例
     */
    public static AuthUser of(Long userId, String username) {
        return new AuthUser(userId, username, null);
    }

    /**
     * 是否已禁用。
     *
     * @return 是否成立
     */
    public boolean isDisabled() {
        return EnableStatus.fromValue(status).isDisabled();
    }
}
