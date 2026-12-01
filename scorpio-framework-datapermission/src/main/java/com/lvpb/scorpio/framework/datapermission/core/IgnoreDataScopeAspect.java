package com.lvpb.scorpio.framework.datapermission.core;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.NonNull;

/**
 * 数据权限豁免切面（19 号规格 Q3-B——@IgnoreDataScope 的执行器）
 *
 * <p><b>补全 forge 未竟项</b>：forge 的 @DataScopeIgnore 注解定义了但拦截器从未消费
 * （05 文档坑 10）——scorpio 按 tenant IgnoreTenantAspect 先例完整实现。</p>
 *
 * @author lvpb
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
