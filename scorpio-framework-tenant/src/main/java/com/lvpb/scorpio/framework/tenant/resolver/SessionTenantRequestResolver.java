package com.lvpb.scorpio.framework.tenant.resolver;

import com.lvpb.scorpio.framework.core.context.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * 会话链租户解析——<b>默认实现</b>
 *
 * <p>读取 {@code UserContext.getTenantId()}，即登录或切换租户时写入的值。
 * 尚未登录、该值为空时，开发环境可改用请求头解析器联调。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class SessionTenantRequestResolver implements TenantRequestResolver {

    /**
     * 会话链解析：UserContext 权威租户。
     *
     * @param request 当前请求（本实现不读请求——会话属性）
     * @return 租户 ID；会话无租户返回 null
     */
    @Override
    public @Nullable Long resolve(@Nullable HttpServletRequest request) {
        return UserContext.getTenantId();
    }
}
