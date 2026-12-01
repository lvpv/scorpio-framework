package com.lvpb.scorpio.framework.datapermission.core;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 数据权限豁免注解（19 号规格 Q3-B——显式跳过通道，AOP 执行器 IgnoreDataScopeAspect）
 *
 * <p><b>对齐先例</b>：tenant 模块 @IgnoreTenant（16 号 Q-T04③）同款姿势——
 * 类级或方法级声明豁免，切面 try-with Scope 包裹，审计可见（代码里显式写出来的跳过）。</p>
 *
 * <p><b>使用纪律</b>：仅供内部任务/数据修复等明确场景——业务接口滥用本注解
 * 会绕过行级防线（code review 重点标注对象）。</p>
 *
 * @author lvpb
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface IgnoreDataScope {
}
