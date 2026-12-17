package com.lvpb.scorpio.framework.auth.spi.path;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.server.PathContainer;
import org.springframework.util.StringUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 启动后仍可追加的登录白名单（CopyOnWrite）。
 *
 * <p>auth 装配 Sa 排除列表时，open 的扫描往往还没跑完，快照是空的。
 * 请求期用 PathPattern 再匹配这份可变名单，{@code {var}} 不会被当成字面量。
 * {@code method} 为 {@code *} 时该模式的全部方法免登录。</p>
 *
 * @author lvpb
 * @since 2026-12-16
 */
public final class LiveExcludePaths {

    private static final PathPatternParser PARSER = new PathPatternParser();
    private static final CopyOnWriteArrayList<Rule> RULES = new CopyOnWriteArrayList<>();

    private LiveExcludePaths() {
    }

    /**
     * 追加一条规则。非法模式或 {@code /**} 丢弃。
     *
     * @param method  HTTP 方法；空或 * 表示全部方法
     * @param pattern Spring / PathPattern 路径
     */
    public static void add(@Nullable String method, @Nullable String pattern) {
        if ((!StringUtils.hasText(pattern)) || pattern.contains("/**")) {
            return;
        }
        String httpMethod = (!StringUtils.hasText(method) ? "*" : method).trim().toUpperCase(Locale.ROOT);
        PathPattern compiled;
        try {
            compiled = PARSER.parse(pattern);
        } catch (RuntimeException ex) {
            return;
        }
        Rule rule = new Rule(httpMethod, pattern, compiled);
        if (!RULES.contains(rule)) {
            RULES.add(rule);
        }
    }

    /**
     * 当前路径模式（去重，供 ExcludePathContributor 读取）。
     *
     * @return 模式列表
     */
    public static List<String> patterns() {
        return RULES.stream().map(Rule::expression).distinct().toList();
    }

    /**
     * 请求期是否命中可变白名单。
     *
     * @param method HTTP 方法
     * @param path   已去掉 contextPath 的路径
     * @return true 免登录校验
     */
    public static boolean matches(@Nullable String method, @Nullable String path) {
        if ((!StringUtils.hasText(path)) || RULES.isEmpty()) {
            return false;
        }
        String httpMethod = (!StringUtils.hasText(method) ? "" : method).trim().toUpperCase(Locale.ROOT);
        PathContainer container;
        try {
            container = PathContainer.parsePath(normalize(path));
        } catch (RuntimeException ex) {
            return false;
        }
        for (Rule rule : RULES) {
            if (!"*".equals(rule.method()) && !rule.method().equals(httpMethod)) {
                continue;
            }
            if (rule.compiled().matches(container)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 去掉 contextPath、query 与分号参数。
     *
     * @param request 当前请求
     * @return 应用内路径
     */
    public static String servletPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if ((StringUtils.hasText(contextPath)) && Objects.nonNull(uri) && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        return normalize(Objects.isNull(uri) ? "/" : uri);
    }

    static void clear() {
        RULES.clear();
    }

    private static String normalize(String path) {
        String value = path;
        int query = value.indexOf('?');
        if (query >= 0) {
            value = value.substring(0, query);
        }
        int semi = value.indexOf(';');
        if (semi >= 0) {
            value = value.substring(0, semi);
        }
        if ((Objects.isNull(value) || value.isEmpty())) {
            return "/";
        }
        return value.startsWith("/") ? value : "/" + value;
    }

    private record Rule(String method, String expression, PathPattern compiled) {
        /**
         * 比较两者是否相等。
         *
         * {@inheritDoc}
         *
         * @param other 另一方
         * @return 是否成立
         */
        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Rule rule)) {
                return false;
            }
            return method.equals(rule.method) && expression.equals(rule.expression);
        }

        /**
         * 返回哈希值。
         *
         * {@inheritDoc}
         *
         * @return 数值
         */
        @Override
        public int hashCode() {
            return 31 * method.hashCode() + expression.hashCode();
        }
    }
}
