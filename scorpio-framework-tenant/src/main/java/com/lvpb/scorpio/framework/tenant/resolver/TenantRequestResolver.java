package com.lvpb.scorpio.framework.tenant.resolver;

import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * 租户身份请求解析 SPI（16 号规格 Q-T08——可信来源链的策略面）
 *
 * <p><b>租户身份是会话属性非请求属性</b>（旧平台安全论证，否决 Header 方案）：
 * 默认实现读 {@code UserContext.getTenantId()}（auth 登录/切换时写入的权威值）。
 * 业务可替换实现域名解析等自有形态。</p>
 *
 * <p>解析失败返回 null（不炸——严格度统一由 Handler 单一判定点裁决）。</p>
 *
 * @author lvpb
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
