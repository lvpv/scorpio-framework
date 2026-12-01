package com.lvpb.scorpio.framework.tenant.web;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.tenant.config.ScorpioTenantProperties;
import com.lvpb.scorpio.framework.tenant.exception.TenantReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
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
import org.jspecify.annotations.NonNull;

/**
 * 租户 Web 过滤器（16 号规格 Q-T08——解析链与 status 防线）
 *
 * <p><b>执行链</b>：traceId(+10) → auth（预留 +12，F3-auth 落地）→
 * <b>tenant(+15)</b> → 安全头(+20) → 请求体限制(+30)。租户解析在认证之后
 * （会话权威值 UserContext.tenantId 由 auth 先写入——旧平台 web=1→auth=2→tenant=3
 * 时序实证的对应）。</p>
 *
 * <p><b>三段逻辑</b>（严格度单一判定点纪律——本层不抛 TENANT_REQUIRED，
 * 双严格度统一在 ScorpioTenantLineHandler）：</p>
 * <ol>
 *   <li>已有值直通（权威值不覆盖——auth 写过即让位）；</li>
 *   <li>resolver 解析（默认会话链；DevHeader 仅 dev）→ <b>status 防线</b>
 *       （禁用抛 TENANT_DISABLED——Q-T07④，欠费停用/封禁即时生效）→ 写入；</li>
 *   <li>resolver 无结果按严格度分流（Q-T02 双严格度）：<b>multiTenant=true</b>
 *       放行（改写期拦截器抛 TENANT_REQUIRED——防线在拦截器层单一判定点）；
 *       <b>multiTenant=false</b> 归平台租户 1（单租户兑底——数据恒带租户标记，
 *       2026-10-31 example-tenant 实测 bug 回填：原实现直接放行致 INSERT 落
 *       null 违反 NOT NULL 约束）；</li>
 *   <li>出口 clear（ThreadLocal 卫生——池化线程防串号）。</li>
 * </ol>
 *
 * @author lvpb
 */
public class TenantWebFilter implements Filter {

    /**
     * 租户身份解析策略
     */
    private final TenantRequestResolver requestResolver;

    /**
     * 租户提供者（可空——status 防线在 Provider 未注册时跳过）
     */
    private final TenantProvider tenantProvider;

    /**
     * 租户配置面（multiTenant 严格度分流）
     */
    private final ScorpioTenantProperties properties;

    /**
     * 构造注入。
     *
     * @param requestResolver 解析策略（非 null）
     * @param tenantProvider  租户提供者（可空）
     * @param properties      租户配置面（非 null）
     */
    public TenantWebFilter(@NonNull TenantRequestResolver requestResolver,
                           TenantProvider tenantProvider,
                           @NonNull ScorpioTenantProperties properties) {
        this.requestResolver = requestResolver;
        this.tenantProvider = tenantProvider;
        this.properties = properties;
    }

    /**
     * 解析与防线。
     *
     * @param request  请求
     * @param response 响应
     * @param chain    过滤器链
     */
    @Override
    public void doFilter(@NonNull ServletRequest request, @NonNull ServletResponse response,
                         @NonNull FilterChain chain) throws IOException, ServletException {
        if (ObjectUtil.isNotNull(TenantContext.getTenantId())) {
            chain.doFilter(request, response);
            return;
        }
        Long tenantId = requestResolver.resolve(HttpServletRequest.class.cast(request));
        if (ObjectUtil.isNotNull(tenantId)) {
            validateTenantStatus(tenantId);
            TenantContext.setTenantId(tenantId);
            try {
                chain.doFilter(request, response);
            } finally {
                TenantContext.clear();
            }
            return;
        }
        if (properties.isMultiTenant()) {
            // 严格模式：无上下文放行——防线在拦截器层单一判定点（改写期抛 TENANT_REQUIRED）
            chain.doFilter(request, response);
            return;
        }
        // 单租户兑底：无上下文归平台租户 1（数据恒带租户标记，未来开多租户零迁移）
        TenantContext.setTenantId(TenantContext.PLATFORM_TENANT_ID);
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    /**
     * status 运行时防线：禁用租户拒绝（Provider 缺省/租户不存在时放行——
     * 存在性校验归业务登录/接入流程，本防线只拦显式禁用）。
     *
     * @param tenantId 租户 ID
     */
    private void validateTenantStatus(Long tenantId) {
        if (ObjectUtil.isNull(tenantProvider)) {
            return;
        }
        TenantInfo info = tenantProvider.findById(tenantId);
        if (ObjectUtil.isNotNull(info) && info.isDisabled()) {
            throw new FrameworkException(TenantReason.TENANT_DISABLED);
        }
    }
}
