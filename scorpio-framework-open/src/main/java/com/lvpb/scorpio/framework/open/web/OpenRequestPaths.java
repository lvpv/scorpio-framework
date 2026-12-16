package com.lvpb.scorpio.framework.open.web;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 开放匹配用的请求路径（去掉 contextPath 与分号参数，不含 query）。
 *
 * @author lvpb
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
        if (uri == null) {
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
        if ((contextPath != null && !contextPath.isBlank()) && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if ((uri == null || uri.isEmpty())) {
            return "/";
        }
        return uri.startsWith("/") ? uri : "/" + uri;
    }
}
