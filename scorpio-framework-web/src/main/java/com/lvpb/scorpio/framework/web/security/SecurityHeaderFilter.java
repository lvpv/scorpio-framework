package com.lvpb.scorpio.framework.web.security;

import com.lvpb.scorpio.framework.web.config.ScorpioWebProperties;
import com.lvpb.scorpio.framework.web.config.ScorpioWebProperties.Security;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 写入安全响应头。配置见 {@code scorpio.web.security-headers.*}；单项置空即关闭，{@code enabled=false} 时不注册。
 *
 * <p>默认包含 {@code X-Content-Type-Options}、{@code X-Frame-Options}（SAMEORIGIN，允许同源 iframe）、
 * {@code Referrer-Policy}、{@code Permissions-Policy}、{@code Content-Security-Policy}（仅 {@code frame-ancestors 'self'}）。
 * {@code Strict-Transport-Security} 只在 HTTPS 请求下发。响应里已有同名头时不覆盖。
 * {@code /auth/**} 追加 {@code Cache-Control: no-store}。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Order(SecurityHeaderFilter.FILTER_ORDER)
public class SecurityHeaderFilter extends OncePerRequestFilter {

    /**
     * Filter 顺序（TraceContextFilter 之后，请求体预检之前）
     */
    public static final int FILTER_ORDER = Ordered.HIGHEST_PRECEDENCE + 20;

    /**
     * 认证路径前缀（命中追加 Cache-Control: no-store）
     */
    public static final String AUTH_PATH_PREFIX = "/auth/";

    /**
     * 认证路径（前缀的裸路径形态，等值匹配）
     */
    private static final String AUTH_PATH_EXACT = "/auth";

    /**
     * 禁缓存值（认证响应）
     */
    private static final String NO_STORE = "no-store";

    /**
     * 响应头 X-Content-Type-Options
     */
    private static final String HEADER_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";

    /**
     * 响应头 X-Frame-Options
     */
    private static final String HEADER_FRAME_OPTIONS = "X-Frame-Options";

    /**
     * 响应头 Referrer-Policy
     */
    private static final String HEADER_REFERRER_POLICY = "Referrer-Policy";

    /**
     * 响应头 Permissions-Policy
     */
    private static final String HEADER_PERMISSIONS_POLICY = "Permissions-Policy";

    /**
     * 响应头 Content-Security-Policy
     */
    private static final String HEADER_CONTENT_SECURITY_POLICY = "Content-Security-Policy";

    /**
     * 响应头 Strict-Transport-Security
     */
    private static final String HEADER_STRICT_TRANSPORT_SECURITY = "Strict-Transport-Security";

    /**
     * 响应头 Cache-Control
     */
    private static final String HEADER_CACHE_CONTROL = "Cache-Control";

    /**
     * 安全头配置（{@link ScorpioWebProperties.Security} 装配期注入快照）
     */
    private final Security security;

    /**
     * 以安全头配置构造。
     *
     * @param security 安全头配置（非 null）
     */
    public SecurityHeaderFilter(@NonNull Security security) {
        this.security = security;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                     @NonNull FilterChain filterChain) throws ServletException, IOException {
        applySecurityHeaders(request, response);
        filterChain.doFilter(request, response);
    }

    /**
     * 落安全头：六项 setIfMissing + HTTPS 才发 HSTS + /auth/** 禁缓存。
     */
    private void applySecurityHeaders(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response) {
        setIfMissing(response, HEADER_CONTENT_TYPE_OPTIONS, security.getContentTypeOptions());
        setIfMissing(response, HEADER_FRAME_OPTIONS, security.getFrameOptions());
        setIfMissing(response, HEADER_REFERRER_POLICY, security.getReferrerPolicy());
        setIfMissing(response, HEADER_PERMISSIONS_POLICY, security.getPermissionsPolicy());
        setIfMissing(response, HEADER_CONTENT_SECURITY_POLICY, security.getContentSecurityPolicy());
        if (request.isSecure()) {
            // HSTS 仅 HTTPS：明文下发给 MITM 改写留门（RFC 6797）
            setIfMissing(response, HEADER_STRICT_TRANSPORT_SECURITY, security.getStrictTransportSecurity());
        }
        if (isAuthPath(request)) {
            // 认证响应（token/会话敏感载荷）禁止任何中间层缓存
            setIfMissing(response, HEADER_CACHE_CONTROL, NO_STORE);
        }
    }

    /**
     * 响应已有同名头，或值为空白时，不写入。
     */
    private void setIfMissing(@NonNull HttpServletResponse response, @NonNull String name, @Nullable String value) {
        if (!StringUtils.hasText(value) || response.containsHeader(name)) {
            return;
        }
        response.setHeader(name, value);
    }

    /**
     * 是否认证路径（剥 contextPath 后匹配 /auth 前缀或裸值）。
     */
    private boolean isAuthPath(@NonNull HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if ((Objects.nonNull(contextPath) && !contextPath.isEmpty()) && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return path.startsWith(AUTH_PATH_PREFIX) || AUTH_PATH_EXACT.equals(path);
    }
}
