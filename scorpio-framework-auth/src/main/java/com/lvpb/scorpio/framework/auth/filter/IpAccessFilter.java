package com.lvpb.scorpio.framework.auth.filter;

import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.auth.spi.IpAccessRuleSource;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.IOException;

/**
 * IP 管控前置过滤器（17 号规格 Q-A05⑦——order +11：traceId 后认证前）
 *
 * <p>连接级访问控制：黑名单 IP 直接 403 零认证消耗。规则源经 SPI
 * 加载（业务实现——动态管理归平台）；无 SPI 零干预（全放行零开销）。</p>
 *
 * <p>DENY 优先于 ALLOW（fail-safe）——规则匹配引擎在 IpRules.isAllowed 内聚。</p>
 *
 * @author lvpb
 */
public class IpAccessFilter implements Filter {

    private final IpAccessRuleSource ruleSource;

    /**
     * 构造注入（ruleSource 可空——无管控系统零开销）。
     *
     * @param ruleSource 规则源 SPI（可空）
     */
    public IpAccessFilter(@Nullable IpAccessRuleSource ruleSource) {
        this.ruleSource = ruleSource;
    }

    /**
     * IP 管控检查。
     *
     * @param request  请求
     * @param response 响应
     * @param chain    过滤器链
     */
    @Override
    public void doFilter(@NonNull ServletRequest request, @NonNull ServletResponse response,
                         @NonNull FilterChain chain) throws IOException, ServletException {
        if (ObjectUtil.isNull(ruleSource)) {
            chain.doFilter(request, response);
            return;
        }
        String ip = getClientIp((HttpServletRequest) request);
        IpAccessRuleSource.IpRules rules = ruleSource.load();
        if (ObjectUtil.isNotNull(rules) && !rules.isAllowed(ip)) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN);
        }
        chain.doFilter(request, response);
    }

    /**
     * 提取客户端 IP（X-Forwarded-For 优先——反向代理场景）。
     *
     * @param request HTTP 请求
     * @return 客户端 IP
     */
    private String getClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StrUtil.isNotBlank(forwarded)) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
