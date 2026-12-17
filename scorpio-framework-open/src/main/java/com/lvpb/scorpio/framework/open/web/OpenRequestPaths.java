package com.lvpb.scorpio.framework.open.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.springframework.util.StringUtils;

/**
 * 开放匹配用的请求路径（去掉 contextPath 与分号参数，不含 query）。
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class OpenRequestPaths {

    private OpenRequestPaths() {
    }

    /**
     * 应用内路径。
     *
     * @param request 当前请求
     * @return 以 / 开头的路径
     */
    public static String lookup(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (Objects.isNull(uri)) {
            return "/";
        }
        int query = uri.indexOf('?');
        if (query >= 0) {
            uri = uri.substring(0, query);
        }
        int semi = uri.indexOf(';');
        if (semi >= 0) {
            uri = uri.substring(0, semi);
        }
        String contextPath = request.getContextPath();
        if ((StringUtils.hasText(contextPath)) && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if ((Objects.isNull(uri) || uri.isEmpty())) {
            return "/";
        }
        return uri.startsWith("/") ? uri : "/" + uri;
    }
}
