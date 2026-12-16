package com.lvpb.scorpio.framework.log.web;

import com.lvpb.scorpio.framework.log.aspect.LogRequestCollector;
import com.lvpb.scorpio.framework.log.aspect.LogRequestSupport;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

/**
 * 基于当前 HttpServletRequest 的采集。仅在 classpath 有 Servlet 时装配。
 */
public class ServletLogRequestSupport implements LogRequestSupport {

    @Override
    public boolean excluded(List<String> excludePaths) {
        HttpServletRequest request = currentRequest();
        if (request == null) {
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

    @Override
    public LogRequestCollector.@Nullable Collected collect() {
        HttpServletRequest request = currentRequest();
        return request == null ? null : LogRequestCollector.collect(request);
    }

    @Override
    public @Nullable String clientIp() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        String ip = request.getRemoteAddr();
        return (ip == null || ip.isBlank()) ? null : ip;
    }

    @Override
    public @Nullable String userAgent() {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return null;
        }
        String ua = request.getHeader("User-Agent");
        return (ua == null || ua.isBlank()) ? null : ua;
    }

    private @Nullable HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }
}
