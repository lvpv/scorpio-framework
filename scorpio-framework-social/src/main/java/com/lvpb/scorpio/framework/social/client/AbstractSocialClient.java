package com.lvpb.scorpio.framework.social.client;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.model.SocialPlatformConfig;
import com.lvpb.scorpio.framework.social.security.SocialOverrideUrlGuard;
import com.lvpb.scorpio.framework.social.spi.SocialClient;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * 社交连接器公共工具。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public abstract class AbstractSocialClient implements SocialClient {

    /**
     * 选择覆盖 URL 或默认值。
     *
     * @param override 配置覆盖
     * @param defaults 默认 URL
     * @return 最终 URL
     */
    protected static @NonNull String urlOrDefault(@Nullable String override, @NonNull String defaults) {
        String trimmed = Objects.isNull(override) ? null : override.trim();
        String resolved = Objects.isNull(trimmed) || trimmed.isEmpty() ? defaults : trimmed;
        SocialOverrideUrlGuard.assertSafeOverride(override, resolved);
        return resolved;
    }

    /**
     * URL 编码。
     *
     * @param raw 原始串
     * @return 编码后
     */
    protected static @NonNull String enc(@NonNull String raw) {
        return URLEncoder.encode(raw, StandardCharsets.UTF_8);
    }

    /**
     * 拼接 OAuth2 授权 URL：client_id / redirect_uri / response_type=code / 可选扩展参数 / state。
     *
     * @param config              平台配置
     * @param defaultAuthorizeUrl 默认授权页
     * @param state               CSRF state
     * @param extraQuery          平台专属查询参数（值会编码）；可空
     * @return 完整授权 URL
     */
    protected static @NonNull String buildOAuthAuthorizeUrl(
            @NonNull SocialPlatformConfig config,
            @NonNull String defaultAuthorizeUrl,
            @NonNull String state,
            @Nullable Map<String, String> extraQuery) {
        requireConfig(config);
        String authorizeUrl = urlOrDefault(config.authorizeUrl(), defaultAuthorizeUrl);
        StringBuilder url = new StringBuilder(authorizeUrl);
        url.append(
                authorizeUrl.indexOf(SocialConstants.Symbol.QUESTION) >= 0
                        ? SocialConstants.Symbol.AMP
                        : SocialConstants.Symbol.QUESTION);
        appendQuery(url, SocialConstants.Param.CLIENT_ID, enc(config.clientId()), false);
        appendQuery(url, SocialConstants.Param.REDIRECT_URI, enc(config.redirectUri()), true);
        appendQuery(url, SocialConstants.Param.RESPONSE_TYPE, SocialConstants.Param.RESPONSE_TYPE_CODE, true);
        if (Objects.nonNull(extraQuery)) {
            for (Map.Entry<String, String> entry : extraQuery.entrySet()) {
                if (!StringUtils.hasText(entry.getKey()) || Objects.isNull(entry.getValue())) {
                    continue;
                }
                appendQuery(url, entry.getKey(), enc(entry.getValue()), true);
            }
        }
        appendQuery(url, SocialConstants.Param.STATE, enc(state), true);
        return url.toString();
    }

    private static void appendQuery(
            @NonNull StringBuilder url, @NonNull String key, @NonNull String value, boolean leadingAmp) {
        if (leadingAmp) {
            url.append(SocialConstants.Symbol.AMP);
        }
        url.append(key).append(SocialConstants.Symbol.EQUALS).append(value);
    }

    /**
     * 取第一个非空白。
     *
     * @param values 候选
     * @return 值；全空则 {@code null}
     */
    @Nullable
    protected static String firstNonBlank(String... values) {
        if (Objects.isNull(values)) {
            return null;
        }
        for (String value : values) {
            if (StringUtils.hasText(value)) {
                return value.trim();
            }
        }
        return null;
    }

    /**
     * 校验配置必填项。
     *
     * @param config 平台配置
     */
    protected static void requireConfig(@NonNull SocialPlatformConfig config) {
        if (isBlank(config.clientId()) || isBlank(config.clientSecret()) || isBlank(config.redirectUri())) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "社交平台配置不完整: " + config.platform());
        }
    }

    /**
     * HTTP 超时（毫秒），来自平台配置。
     *
     * @param config 平台配置
     * @return 超时毫秒
     */
    protected static int httpTimeoutMs(@NonNull SocialPlatformConfig config) {
        return config.httpTimeoutMs();
    }

    private static boolean isBlank(@Nullable String value) {
        return !StringUtils.hasText(value);
    }
}
