package com.lvpb.scorpio.framework.social.model;

import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import org.jspecify.annotations.NonNull;

/**
 * 跳转第三方授权前的票据。
 *
 * @param platform     平台
 * @param authorizeUrl 完整授权 URL（含 state）
 * @param state        CSRF state（回调须原样带回）
 * @author lvpb
 * @since 2026-12-10
 */
public record SocialAuthorizeTicket(
        @NonNull SocialPlatform platform,
        @NonNull String authorizeUrl,
        @NonNull String state) {
}
