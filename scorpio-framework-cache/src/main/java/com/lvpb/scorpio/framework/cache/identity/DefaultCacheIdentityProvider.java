package com.lvpb.scorpio.framework.cache.identity;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import org.jspecify.annotations.Nullable;

/**
 * 默认身份实现（core 上下文直读）
 *
 * <p>core 上下文域即唯一事实源：auth 登录拦截器每请求从会话还原快照写入、
 * 后台任务经执行身份写入——本实现只做直读转发，零状态零缓存。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class DefaultCacheIdentityProvider implements CacheIdentityProvider {

    /**
     * 解析当前上下文身份（TenantContext/UserContext 直读）。
     *
     * @return 身份材料（字段可空——scope 侧判缺失）
     */
    @Override
    public @Nullable CacheIdentity resolve() {
        return new CacheIdentity(TenantContext.getTenantId(), UserContext.getUserId(),
                UserContext.getActiveOrgId());
    }
}