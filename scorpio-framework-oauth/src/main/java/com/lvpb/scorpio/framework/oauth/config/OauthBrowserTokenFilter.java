package com.lvpb.scorpio.framework.oauth.config;

import cn.hutool.core.util.StrUtil;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 授权码 / 隐藏式浏览器流：把会话 Cookie 提升为 {@code Authorization: Bearer …} 头。
 *
 * <p>基线关闭 {@code isReadCookie}（SPA Bearer），且 Cookie 不能安全承载带空格的
 * {@code Bearer } 前缀；因此登录后只落原始 token Cookie，由本过滤器在 {@code /oauth2/**}
 * 上补齐 Header，供 authorize / doConfirm 识别登录态。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class OauthBrowserTokenFilter extends OncePerRequestFilter {

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path == null || !path.contains("/oauth2/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (StrUtil.isNotBlank(request.getHeader("Authorization"))) {
            filterChain.doFilter(request, response);
            return;
        }
        String cookieToken = readTokenCookie(request);
        if (StrUtil.isBlank(cookieToken)) {
            filterChain.doFilter(request, response);
            return;
        }
        String header = cookieToken.regionMatches(true, 0, "Bearer ", 0, 7)
                ? cookieToken
                : "Bearer " + cookieToken;
        filterChain.doFilter(new BearerHeaderRequest(request, header), response);
    }

    @Nullable
    private static String readTokenCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null || cookies.length == 0) {
            return null;
        }
        String tokenName = StpUtil.getTokenName();
        for (Cookie cookie : cookies) {
            if (tokenName.equals(cookie.getName()) && StrUtil.isNotBlank(cookie.getValue())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static final class BearerHeaderRequest extends HttpServletRequestWrapper {

        private final String authorization;

        private BearerHeaderRequest(HttpServletRequest request, String authorization) {
            super(request);
            this.authorization = authorization;
        }

        @Override
        public String getHeader(String name) {
            if ("Authorization".equalsIgnoreCase(name)) {
                return authorization;
            }
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            if ("Authorization".equalsIgnoreCase(name)) {
                return Collections.enumeration(List.of(authorization));
            }
            return super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            List<String> names = Collections.list(super.getHeaderNames());
            boolean present = names.stream().anyMatch(n -> "Authorization".equalsIgnoreCase(n));
            if (!present) {
                names.add("Authorization");
            }
            return Collections.enumeration(names);
        }
    }
}
