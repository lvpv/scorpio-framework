package com.lvpb.scorpio.framework.social.model;

import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 外部 IdP 换码后的用户档案（尚未映射本系统用户）。
 *
 * @param platform   平台
 * @param openId     平台侧用户唯一标识（写入绑定表 / social_user_id）
 * @param unionId    跨应用统一 ID（可空）
 * @param nickname   昵称（可空）
 * @param avatar     头像 URL（可空）
 * @param rawPayload 原始响应摘要（可空，仅调试）
 * @author lvpb
 * @since 2026-12-10
 */
public record SocialProfile(
        @NonNull SocialPlatform platform,
        @NonNull String openId,
        @Nullable String unionId,
        @Nullable String nickname,
        @Nullable String avatar,
        @Nullable String rawPayload) {
}
