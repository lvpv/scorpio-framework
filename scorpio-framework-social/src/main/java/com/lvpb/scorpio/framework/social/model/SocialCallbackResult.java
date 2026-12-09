package com.lvpb.scorpio.framework.social.model;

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
        return boundUser != null;
    }
}
