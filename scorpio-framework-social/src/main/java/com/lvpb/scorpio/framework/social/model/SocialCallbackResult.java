package com.lvpb.scorpio.framework.social.model;

import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 授权码换档结果：已绑定可直接登录；未绑定需业务引导绑定。
 *
 * @param profile  IdP 档案
 * @param boundUser 已绑定用户；未绑定为 {@code null}
 * @author lvpb
 * @since 2026-12-10
 */
public record SocialCallbackResult(
        @NonNull SocialProfile profile,
        @Nullable SocialBoundUser boundUser) {

    /**
     * 是否已绑定本系统用户。
     *
     * @return true 已绑定
     */
    public boolean bound() {
        return Objects.nonNull(boundUser);
    }

    /**
     * 回调 HTTP 视图体（仅社交域字段，不含 oauth grantHint）。
     *
     * <p>键名一律 {@link SocialConstants.Field}。
     *
     * @param state 原 state（可空）
     * @return 有序 Map，便于直接塞进 {@code ActionResult}
     */
    public @NonNull Map<String, Object> toMap(@Nullable String state) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put(SocialConstants.Field.PLATFORM, profile.platform().code());
        data.put(SocialConstants.Field.OPEN_ID, profile.openId());
        data.put(SocialConstants.Field.UNION_ID, profile.unionId());
        data.put(SocialConstants.Field.NICKNAME, profile.nickname());
        data.put(SocialConstants.Field.AVATAR, profile.avatar());
        data.put(SocialConstants.Field.BOUND, bound());
        data.put(
                SocialConstants.Field.USER_ID,
                Objects.isNull(boundUser) ? null : String.valueOf(boundUser.userId()));
        data.put(SocialConstants.Field.STATE, state);
        return data;
    }
}
