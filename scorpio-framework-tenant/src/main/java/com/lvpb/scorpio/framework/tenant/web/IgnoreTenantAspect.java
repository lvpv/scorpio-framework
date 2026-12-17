package com.lvpb.scorpio.framework.tenant.web;

import com.lvpb.scorpio.framework.tenant.context.TenantIgnoreScope;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.NonNull;

/**
 * 越租户切面：{@link IgnoreTenant} → {@link TenantIgnoreScope}。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Aspect
public class IgnoreTenantAspect {

    /**
     * 类级或方法级注解命中即豁免。
     *
     * @param joinPoint 切点
     * @return 目标返回值
     * @throws Throwable 目标异常透传
     */
    @Around("@within(com.lvpb.scorpio.framework.tenant.web.IgnoreTenant) "
            + "|| @annotation(com.lvpb.scorpio.framework.tenant.web.IgnoreTenant)")
    public Object around(@NonNull ProceedingJoinPoint joinPoint) throws Throwable {
        try (TenantIgnoreScope ignored = TenantIgnoreScope.open()) {
            return joinPoint.proceed();
        }
    }
}
