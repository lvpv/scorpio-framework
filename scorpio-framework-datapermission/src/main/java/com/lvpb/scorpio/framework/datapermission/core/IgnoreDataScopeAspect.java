package com.lvpb.scorpio.framework.datapermission.core;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.NonNull;

/**
 * 数据权限豁免切面（@IgnoreDataScope 的执行器）
 *
 * <p>把 {@code @IgnoreDataScope} 接到数据权限拦截器上，请求内跳过行级改写。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Aspect
public class IgnoreDataScopeAspect {

    /**
     * 类级或方法级注解命中即豁免。
     *
     * @param joinPoint 切点
     * @return 目标返回值
     * @throws Throwable 目标异常透传
     */
    @Around("@within(com.lvpb.scorpio.framework.datapermission.core.IgnoreDataScope) "
            + "|| @annotation(com.lvpb.scorpio.framework.datapermission.core.IgnoreDataScope)")
    public Object around(@NonNull ProceedingJoinPoint joinPoint) throws Throwable {
        // 对齐 tenant IgnoreTenantAspect：先标记、后执行、finally 清理
        // （DataScopeIgnoreContext.markSkip 是包私有——切面经反射不优雅，
        //  这里经 Support 公开包装——单类入口）
        com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreSupport.mark();
        try {
            return joinPoint.proceed();
        } finally {
            com.lvpb.scorpio.framework.datapermission.core.DataScopeIgnoreSupport.clear();
        }
    }
}
