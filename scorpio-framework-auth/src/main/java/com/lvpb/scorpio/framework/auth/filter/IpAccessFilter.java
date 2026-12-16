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
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * IP 管控过滤器（无 {@link IpAccessRuleSource} 时全放行）。
 *
 * @author lvpb
 */
@RequiredArgsConstructor
public class IpAccessFilter implements Filter {

    private final @Nullable IpAccessRuleSource ruleSource;

    @Override
    public void doFilter(
            @NonNull ServletRequest request,
            @NonNull ServletResponse response,
            @NonNull FilterChain chain) throws IOException, ServletException {
        if (ruleSource == null) {
            chain.doFilter(request, response);
            return;
        }
        String ip = resolveClientIp((HttpServletRequest) request);
        IpAccessRuleSource.IpRules rules = ruleSource.load();
        if (rules != null && !rules.isAllowed(ip)) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN);
        }
        chain.doFilter(request, response);
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String fromContext = RequestContext.getClientIp();
        if ((fromContext != null && !fromContext.isBlank())) {
            return fromContext;
        }
        String forwarded = request.getHeader(AuthConstant.FORWARDED_HEADER_KEY);
        if ((forwarded != null && !forwarded.isBlank())) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
