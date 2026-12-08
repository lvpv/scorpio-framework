package com.lvpb.scorpio.framework.oauth.spi;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 验身成功用户。
 *
 * @param userId   写入 loginId
 * @param username 写入 TokenSession，可空
 */
public record OauthAuthenticatedUser(@NonNull Long userId, @Nullable String username) {

    public static OauthAuthenticatedUser build(@NonNull Long userId, @Nullable String username) {
        return new OauthAuthenticatedUser(userId, username);
    }
}
