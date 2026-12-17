package com.lvpb.scorpio.framework.log.aspect;

import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.region.IpRegionInfo;
import com.lvpb.scorpio.framework.core.region.IpRegionParser;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * Servlet 请求六件采集。仅由 {@code ServletLogRequestSupport} 调用。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public final class LogRequestCollector {

    private static final String HEADER_PAGE_PATH = "X-Page-Path";
    private static final String HEADER_PAGE_TITLE = "X-Page-Title";
    private static final String HEADER_CLIENT_CODE = "X-Client-Code";

    private LogRequestCollector() {
    }

    /**
     * 采集当前请求上的日志字段。
     *
     * @param request 请求
     * @return 结果
     */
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

    /**
     * 把客户端 IP 解析成地点文本。
     *
     * @param clientIp 客户端IP
     * @return 文本
     */
    public static String locate(@Nullable String clientIp) {
        if (!StringUtils.hasText(clientIp)) {
            return "";
        }
        try {
            IpRegionInfo info = IpRegionParser.of(clientIp);
            if (Objects.nonNull(info)) {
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
        if (StringUtils.hasText(part) && !"0".equals(part)) {
            text.append(part);
        }
    }

    private static String nullToEmpty(@Nullable String value) {
        return Objects.isNull(value) ? "" : value;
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
