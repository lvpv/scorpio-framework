package com.lvpb.scorpio.framework.tenant.web;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.tenant.config.ScorpioTenantProperties;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.tenant.resolver.TenantRequestResolver;
import com.lvpb.scorpio.framework.tenant.spi.TenantInfo;
import com.lvpb.scorpio.framework.tenant.spi.TenantProvider;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;

/**
 * 租户 Web 过滤器（解析链与 status 防线）
 *
 * <p>出口恒清 {@link TenantContext}（含入口已有值的信任路径），防线程池串号。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class TenantWebFilter implements Filter {

    private final TenantRequestResolver requestResolver;
    private final TenantProvider tenantProvider;
    private final ScorpioTenantProperties properties;

    /**
     * 创建实例。
     *
     * @param requestResolver 请求解析器
     * @param tenantProvider 租户提供方
     * @param properties 配置
     */
    public TenantWebFilter(@NonNull TenantRequestResolver requestResolver,
                           TenantProvider tenantProvider,
                           @NonNull ScorpioTenantProperties properties) {
        this.requestResolver = requestResolver;
        this.tenantProvider = tenantProvider;
        this.properties = properties;
    }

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
    public void doFilter(@NonNull ServletRequest request, @NonNull ServletResponse response,
                         @NonNull FilterChain chain) throws IOException, ServletException {
        boolean clearOnExit = false;
        try {
            Long existing = TenantContext.getTenantId();
            if (Objects.nonNull(existing)) {
                log.warn("[scorpio][tenant] 入口已有 TenantContext tenantId={}（信任本请求，出口清理）", existing);
                clearOnExit = true;
                chain.doFilter(request, response);
                return;
            }
            Long tenantId = requestResolver.resolve(HttpServletRequest.class.cast(request));
            if (Objects.nonNull(tenantId)) {
                validateTenantStatus(tenantId);
                TenantContext.setTenantId(tenantId);
                clearOnExit = true;
                chain.doFilter(request, response);
                return;
            }
            if (properties.isMultiTenant()) {
                chain.doFilter(request, response);
                return;
            }
            TenantContext.setTenantId(TenantContext.PLATFORM_TENANT_ID);
            clearOnExit = true;
            chain.doFilter(request, response);
        } finally {
            if (clearOnExit) {
                TenantContext.clear();
            }
        }
    }

    private void validateTenantStatus(Long tenantId) {
        if (Objects.isNull(tenantProvider)) {
            return;
        }
        TenantInfo info = tenantProvider.findById(tenantId);
        if (Objects.nonNull(info) && info.isDisabled()) {
            throw new FrameworkException(TenantReason.TENANT_DISABLED);
        }
    }
}
