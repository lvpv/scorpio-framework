package com.lvpb.scorpio.framework.oauth.spi;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 验身成功用户。
 *
 * @param userId   写入 loginId
 * @param username 写入 TokenSession，可空
 *
 * @author lvpb
 * @since 2026-12-09
 */
public record OauthAuthenticatedUser(@NonNull Long userId, @Nullable String username) {

    /**
     * 按当前条件构建结果。
     *
     * @param userId 用户标识
     * @param username 用户名
     * @return 新的实例
     */
    public static OauthAuthenticatedUser build(@NonNull Long userId, @Nullable String username) {
        return new OauthAuthenticatedUser(userId, username);
    }
}
