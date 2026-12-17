package com.lvpb.scorpio.framework.social.spi;

import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.model.SocialBoundUser;
import com.lvpb.scorpio.framework.social.model.SocialProfile;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 社交账号与本系统用户的绑定存储。由业务表实现，本模块不建表。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public interface SocialAccountStore {

    /**
     * 按平台 + openId 查找已绑定用户。
     *
     * @param platform 平台
     * @param openId   平台用户 ID
     * @return 绑定用户；未绑定返回 {@code null}
     */
    @Nullable
    SocialBoundUser findBound(@NonNull SocialPlatform platform, @NonNull String openId);

    /**
     * 将社交档案绑定到本系统用户（幂等更新昵称/头像等）。
     *
     * @param userId  本系统用户 ID
     * @param profile IdP 档案
     * @return 绑定后的用户视图
     */
    @NonNull
    SocialBoundUser bind(@NonNull Long userId, @NonNull SocialProfile profile);

    /**
     * 解除指定用户与社交账号的绑定（须匹配 {@code userId}）。
     *
     * @param userId   本系统用户 ID
     * @param platform 平台
     * @param openId   平台用户 ID
     */
    void unbind(@NonNull Long userId, @NonNull SocialPlatform platform, @NonNull String openId);
}
