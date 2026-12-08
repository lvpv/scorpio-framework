package com.lvpb.scorpio.framework.oauth.spi;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 业务验身：供各 {@code GrantTypeHandler} 调用（password / sms_code / qr_code / social）。
 *
 * @author lvpb
 * @since 2026-12-05
 */
public interface OauthUserAuthenticator {

    @NonNull
    OauthAuthenticatedUser authenticatePassword(@Nullable String username, @Nullable String password);

    @NonNull
    OauthAuthenticatedUser authenticateSms(@Nullable String phone, @Nullable String code);

    @NonNull
    OauthAuthenticatedUser authenticateQr(@Nullable String qrCodeId);

    @NonNull
    OauthAuthenticatedUser authenticateSocial(@Nullable String platform, @Nullable String socialUserId);
}
