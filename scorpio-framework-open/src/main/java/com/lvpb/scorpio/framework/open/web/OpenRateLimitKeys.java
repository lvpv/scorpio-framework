package com.lvpb.scorpio.framework.open.web;

import com.lvpb.scorpio.framework.open.constant.OpenConstants;

import java.util.Locale;

/**
 * 开放限流键（{@code scorpio:open:ratelimit:{appId}:{METHOD}:{pattern}}）。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class OpenRateLimitKeys {

    private OpenRateLimitKeys() {
    }

    /**
     * 组装限流桶键。pattern 是路由模板或配置路径，不是展开后的请求 URI。
     *
     * @param appId   调用方（免签且仍限流时用 {@code anonymous}）
     * @param method  HTTP 方法
     * @param pattern 路由模式
     * @return Redis 桶键
     */
    public static String key(String appId, String method, String pattern) {
        return OpenConstants.RATE_LIMIT_KEY_PREFIX
                + appId + ":" + method.toUpperCase(Locale.ROOT) + ":" + pattern;
    }
}
