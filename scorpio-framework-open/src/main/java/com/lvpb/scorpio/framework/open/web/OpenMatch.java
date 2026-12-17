package com.lvpb.scorpio.framework.open.web;

import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import org.jspecify.annotations.Nullable;

/**
 * 一次开放命中（HTTP 方法 + 路由模式 + 具体请求路径）。
 *
 * @param method      HTTP 方法（大写）
 * @param pattern     Spring 路径模式或配置路径（限流 / 幂等键用）
 * @param requestPath 去掉 contextPath 的具体路径（策略匹配与验签 path 用）
 * @param annotation  静态注解；配置路径命中时为 null
 * @author lvpb
 * @since 2026-12-16
 */
public record OpenMatch(
        String method,
        String pattern,
        String requestPath,
        @Nullable OpenApi annotation) {
}
