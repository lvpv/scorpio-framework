package com.lvpb.scorpio.framework.social.model;

import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 已绑定的本系统用户。
 *
 * @param userId   本系统用户 ID
 * @param username 登录名（可空；写入会话）
 * @param platform 平台
 * @param openId   平台 openId
 * @author lvpb
 * @since 2026-12-10
 */
public record SocialBoundUser(
        @NonNull Long userId,
        @Nullable String username,
        @NonNull SocialPlatform platform,
        @NonNull String openId) {
}
