package com.lvpb.scorpio.framework.oauth.endpoint;

import org.jspecify.annotations.NonNull;

/**
 * H5 {@code getRedirectUri} 成功体：已拼好的回调地址（含 code / token）。
 *
 * @param redirectUri 浏览器应跳转的完整 URL
 *
 * @author lvpb
 * @since 2026-12-09
 */
public record OauthRedirectUriResult(@NonNull String redirectUri) {
}
