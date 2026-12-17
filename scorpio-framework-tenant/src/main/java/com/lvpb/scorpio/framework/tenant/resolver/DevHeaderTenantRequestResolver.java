package com.lvpb.scorpio.framework.tenant.resolver;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * Dev 联调 Header 解析通道（<b>仅开发环境，生产红线</b>）
 *
 * <p>仅当 {@code scorpio.tenant.dev-header-resolver-enabled=true} 时装配，供开发环境模拟租户。
 * 外部伪造请求头即可越权，生产环境不要开启。正式切租户应更新登录态，服务间透传走网关或内部签名。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class DevHeaderTenantRequestResolver implements TenantRequestResolver {

    /**
     * Dev 联调 Header 名
     */
    private static final String DEV_HEADER = "X-Tenant-Id";

    /**
     * Header 解析（数字校验——非法值视为无租户）。
     *
     * @param request 当前请求
     * @return 租户 ID；Header 缺失或非数字返回 null
     */
    @Override
    public @Nullable Long resolve(@Nullable HttpServletRequest request) {
        if (Objects.isNull(request)) {
            return null;
        }
        String header = request.getHeader(DEV_HEADER);
        if (!StringUtils.hasText(header)) {
            return null;
        }
        try {
            return Long.valueOf(header.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
