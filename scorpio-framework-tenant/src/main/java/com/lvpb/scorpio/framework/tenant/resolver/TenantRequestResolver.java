package com.lvpb.scorpio.framework.tenant.resolver;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * 租户身份请求解析 SPI（可信来源链的策略面）
 *
 * <p>租户身份来自登录会话，不来自可伪造的请求头。
 * 默认实现读 {@code UserContext.getTenantId()}，由登录或切换租户时写入。
 * 业务可以改成按域名等方式解析。</p>
 *
 * <p>解析失败返回 null。是否拒绝请求由行级处理器统一判定。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface TenantRequestResolver {

    /**
     * 从 HTTP 请求解析租户 ID。
     *
     * @param request 当前请求
     * @return 租户 ID；无法解析返回 null
     */
    @Nullable
    Long resolve(HttpServletRequest request);
}
