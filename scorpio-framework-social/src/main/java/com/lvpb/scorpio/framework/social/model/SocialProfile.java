package com.lvpb.scorpio.framework.social.model;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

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

    /**
     * 从绑定请求体解析档案（要求 {@link SocialConstants.Field#OPEN_ID}）。
     *
     * @param platform 平台
     * @param body     请求字段，见 {@link SocialConstants.Field}
     * @return 档案
     */
    public static @NonNull SocialProfile fromBody(
            @NonNull SocialPlatform platform, @Nullable Map<String, String> body) {
        String openId = Objects.isNull(body) ? null : body.get(SocialConstants.Field.OPEN_ID);
        if (!StringUtils.hasText(openId)) {
            throw new BusinessException(
                    CoreExceptionCode.INVALID_PARAM, SocialConstants.Field.OPEN_ID + " 不能为空");
        }
        return new SocialProfile(
                platform,
                openId.trim(),
                body.get(SocialConstants.Field.UNION_ID),
                body.get(SocialConstants.Field.NICKNAME),
                body.get(SocialConstants.Field.AVATAR),
                null);
    }
}
