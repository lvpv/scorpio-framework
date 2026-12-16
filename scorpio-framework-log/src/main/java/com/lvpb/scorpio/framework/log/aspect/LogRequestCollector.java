package com.lvpb.scorpio.framework.log.aspect;

import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.region.IpRegionInfo;
import com.lvpb.scorpio.framework.core.region.IpRegionParser;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * Servlet 请求六件采集。仅由 {@code ServletLogRequestSupport} 调用。
 */
public final class LogRequestCollector {

    private static final String HEADER_PAGE_PATH = "X-Page-Path";
    private static final String HEADER_PAGE_TITLE = "X-Page-Title";
    private static final String HEADER_CLIENT_CODE = "X-Client-Code";

    private LogRequestCollector() {
    }

    public static Collected collect(HttpServletRequest request) {
        return new Collected(
                nullToEmpty(TraceContext.getTraceId()),
                nullToEmpty(request.getRemoteAddr()),
                nullToEmpty(request.getHeader("User-Agent")),
                nullToEmpty(request.getHeader(HEADER_CLIENT_CODE)),
                nullToEmpty(request.getHeader(HEADER_PAGE_PATH)),
                nullToEmpty(request.getHeader(HEADER_PAGE_TITLE)),
                request.getMethod(),
                request.getRequestURI());
    }

    public static String locate(@Nullable String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "";
        }
        try {
            IpRegionInfo info = IpRegionParser.of(clientIp);
            if (info != null) {
                return regionText(info);
            }
        } catch (Exception ignored) {
            // 解析失败不影响日志主体
        }
        return "";
    }

    private static String regionText(IpRegionInfo info) {
        StringBuilder text = new StringBuilder();
        appendKnown(text, info.province());
        appendKnown(text, info.city());
        return text.toString();
    }

    private static void appendKnown(StringBuilder text, String part) {
        if (part != null && !part.isBlank() && !"0".equals(part)) {
            text.append(part);
        }
    }

    private static String nullToEmpty(@Nullable String value) {
        return value == null ? "" : value;
    }

    public record Collected(
            String traceId,
            String clientIp,
            String userAgent,
            String clientCode,
            String pagePath,
            String pageTitle,
            String method,
            String uri) {
    }
}
