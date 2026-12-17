package com.lvpb.scorpio.framework.datapermission.core;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 数据权限豁免注解（显式跳过通道，AOP 执行器 IgnoreDataScopeAspect）
 *
 * <p>标在类或方法上。切面在该方法内跳过数据权限，调用结束后恢复。</p>
 *
 * <p><b>使用纪律</b>：仅供内部任务/数据修复等明确场景——业务接口滥用本注解
 * 会绕过行级防线（code review 重点标注对象）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface IgnoreDataScope {
}
