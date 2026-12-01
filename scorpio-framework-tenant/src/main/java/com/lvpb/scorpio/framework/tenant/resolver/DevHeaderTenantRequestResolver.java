package com.lvpb.scorpio.framework.tenant.resolver;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import cn.hutool.core.util.ObjectUtil;

/**
 * Dev 联调 Header 解析通道（16 号规格 Q-T08——<b>仅开发环境，生产红线</b>）
 *
 * <p>{@code @ConditionalOnProperty(scorpio.tenant.dev-header-resolver-enabled=true)}
 * 才装配。设计用途：F3-auth 落地前的租户模拟联调。外部伪造头即越权——
 * 生产环境绝不开启（旧平台 Javadoc 安全论证：租户切换走切换接口更新登录态，
 * 微服务透传走网关注入或内部签名，而非开放外部头）。</p>
 *
 * @author lvpb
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
        if (ObjectUtil.isNull(request)) {
            return null;
        }
        String header = request.getHeader(DEV_HEADER);
        if (StrUtil.isBlank(header) || !NumberUtil.isLong(header)) {
            return null;
        }
        return Long.valueOf(header);
    }
}
