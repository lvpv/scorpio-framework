package com.lvpb.scorpio.framework.web.filter;

import java.util.Objects;
import java.util.UUID;

import com.lvpb.scorpio.framework.core.context.RequestContext;
import com.lvpb.scorpio.framework.core.context.RequestInfo;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 在请求入口签发 traceId，写入 {@link TraceContext}、MDC、{@link RequestContext} 和响应头 {@code X-Trace-Id}。
 * 上游带 {@code X-Request-Id} 时透传，否则本地生成。请求结束清理 ThreadLocal 与 MDC。
 *
 * <p>异步 dispatch 不重复处理。客户端 IP 取 {@code X-Forwarded-For} 第一段，不校验代理是否可信。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Order(TraceContextFilter.FILTER_ORDER)
public class TraceContextFilter extends OncePerRequestFilter {

    /**
     * Filter 顺序（web 内最早，预留更外层的网关/字符编码 Filter 位）
     */
    public static final int FILTER_ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    /**
     * 上游请求 ID 头（网关/前置服务签发，命中则透传为 traceId）
     */
    public static final String REQUEST_ID_HEADER = "X-Request-Id";

    /**
     * 响应回显头（客户端拿本次请求的 traceId）
     */
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    /**
     * MDC 键，日志 pattern 用 {@code %X{traceId}} 取值。
     */
    public static final String MDC_TRACE_ID_KEY = "traceId";

    /** 可选客户端编码头（开放平台 / 管理台约定） */
    public static final String CLIENT_CODE_HEADER = "X-Client-Code";

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return true;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        TraceContext.setTraceId(traceId);
        MDC.put(MDC_TRACE_ID_KEY, traceId);
        RequestContext.set(buildRequestInfo(request, traceId));
        try {
            response.setHeader(TRACE_ID_HEADER, traceId);
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_TRACE_ID_KEY);
            TraceContext.clear();
            RequestContext.clear();
        }
    }

    private String resolveTraceId(@NonNull HttpServletRequest request) {
        String upstreamId = blankToNull(request.getHeader(REQUEST_ID_HEADER));
        return Objects.nonNull(upstreamId) ? upstreamId : UUID.randomUUID().toString().replace("-", "");
    }

    private static @NonNull RequestInfo buildRequestInfo(
            @NonNull HttpServletRequest request, @NonNull String traceId) {
        Locale locale = request.getLocale();
        return RequestInfo.builder()
                .traceId(traceId)
                .clientCode(blankToNull(request.getHeader(CLIENT_CODE_HEADER)))
                .clientIp(resolveClientIp(request))
                .userAgent(blankToNull(request.getHeader("User-Agent")))
                .locale(Objects.isNull(locale) ? null : locale.toLanguageTag())
                .timezone(blankToNull(request.getHeader("X-Timezone")))
                .build();
    }

    /**
     * 客户端 IP：优先 {@code X-Forwarded-For} 第一段，否则 {@code RemoteAddr}。不校验代理是否可信。
     */
    private static @Nullable String resolveClientIp(@NonNull HttpServletRequest request) {
        String forwarded = blankToNull(request.getHeader("X-Forwarded-For"));
        if (Objects.nonNull(forwarded)) {
            int comma = forwarded.indexOf(',');
            String first = (comma >= 0 ? forwarded.substring(0, comma) : forwarded).trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        return blankToNull(request.getRemoteAddr());
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
