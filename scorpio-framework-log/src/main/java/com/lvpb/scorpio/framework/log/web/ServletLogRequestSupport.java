package com.lvpb.scorpio.framework.log.web;

import com.lvpb.scorpio.framework.log.aspect.LogRequestCollector;
import com.lvpb.scorpio.framework.log.aspect.LogRequestSupport;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Objects;

/**
 * 基于当前 HttpServletRequest 的采集。仅在 classpath 有 Servlet 时装配。
 *
 * @author lvpb
 * @since 2026-12-17
 */
public class ServletLogRequestSupport implements LogRequestSupport {

    @Override
    public boolean excluded(List<String> excludePaths) {
        HttpServletRequest request = currentRequest();
        if (Objects.isNull(request)) {
            return false;
        }
        String uri = request.getRequestURI();
        for (String path : excludePaths) {
            if (uri.startsWith(path)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 采集当前请求上的日志字段。
     *
     * @return 结果
     */
    @Override
    public LogRequestCollector.@Nullable Collected collect() {
        HttpServletRequest request = currentRequest();
        return Objects.isNull(request) ? null : LogRequestCollector.collect(request);
    }

    /**
     * 返回当前请求的客户端 IP。
     *
     * @return 文本
     */
    @Override
    public @Nullable String clientIp() {
        HttpServletRequest request = currentRequest();
        if (Objects.isNull(request)) {
            return null;
        }
        String ip = request.getRemoteAddr();
        return (!StringUtils.hasText(ip)) ? null : ip;
    }

    /**
     * 返回当前请求的 User-Agent。
     *
     * @return 文本
     */
    @Override
    public @Nullable String userAgent() {
        HttpServletRequest request = currentRequest();
        if (Objects.isNull(request)) {
            return null;
        }
        String ua = request.getHeader("User-Agent");
        return (!StringUtils.hasText(ua)) ? null : ua;
    }

    private @Nullable HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }
}
