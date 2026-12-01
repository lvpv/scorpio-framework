package com.lvpb.scorpio.framework.tenant.resolver;

import com.lvpb.scorpio.framework.core.context.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * 会话链租户解析——<b>默认实现</b>（16 号规格 Q-T08 修正版）
 *
 * <p>读 {@code UserContext.getTenantId()}：F3-auth 落地后登录/切换接口写入的
 * <b>权威值</b>（core UserContext.tenantId 字段的预留在此兑现）。
 * auth 未落地期间该值为 null——走 DevHeaderResolver 联调（dev-only）。</p>
 *
 * @author lvpb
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
