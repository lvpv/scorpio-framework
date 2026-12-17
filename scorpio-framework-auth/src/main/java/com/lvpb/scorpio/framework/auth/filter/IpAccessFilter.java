package com.lvpb.scorpio.framework.auth.filter;

import com.lvpb.scorpio.framework.auth.constant.AuthConstant;
import com.lvpb.scorpio.framework.auth.spi.ip.IpAccessRuleSource;
import com.lvpb.scorpio.framework.core.context.RequestContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * IP 管控过滤器（无 {@link IpAccessRuleSource} 时全放行）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@RequiredArgsConstructor
public class IpAccessFilter implements Filter {

    private final @Nullable IpAccessRuleSource ruleSource;

    /**
     * 处理当前请求，并继续过滤链。
     *
     * {@inheritDoc}
     *
     * @param request 请求
     * @param response 响应
     * @param chain 过滤链
     */
    @Override
    public void doFilter(
            @NonNull ServletRequest request,
            @NonNull ServletResponse response,
            @NonNull FilterChain chain) throws IOException, ServletException {
        if (Objects.isNull(ruleSource)) {
            chain.doFilter(request, response);
            return;
        }
        String ip = resolveClientIp((HttpServletRequest) request);
        IpAccessRuleSource.IpRules rules = ruleSource.load();
        if (Objects.nonNull(rules) && !rules.isAllowed(ip)) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN);
        }
        chain.doFilter(request, response);
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String fromContext = RequestContext.getClientIp();
        if ((StringUtils.hasText(fromContext))) {
            return fromContext;
        }
        String forwarded = request.getHeader(AuthConstant.FORWARDED_HEADER_KEY);
        if ((StringUtils.hasText(forwarded))) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
