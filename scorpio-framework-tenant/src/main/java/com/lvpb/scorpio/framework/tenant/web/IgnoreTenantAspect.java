package com.lvpb.scorpio.framework.tenant.web;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.NonNull;

/**
 * 越租户切面（16 号规格 Q-T04③——@IgnoreTenant 的执行器）
 *
 * <p>core {@link TenantIgnoreScope} 的语法糖：try-with 包裹目标执行段，
 * 作用域结束自动恢复——不另起 ThreadLocal（11 号规格：Scope 是唯一合法通道）。</p>
 *
 * @author lvpb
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
        try (var ignored = TenantContext.ignore()) {
            return joinPoint.proceed();
        }
    }
}
