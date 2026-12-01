package com.lvpb.scorpio.framework.tenant.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 越租户注解（16 号规格 Q-T04③——声明式豁免，core Scope 的语法糖）
 *
 * <p>方法/类级：标注的执行段跳过租户过滤（运营报表/管理接口跨租户查询）。
 * 切面内部走 core 的 {@code TenantContext.ignore()}（TenantIgnoreScope）——
 * 唯一合法越租户通道，11 号规格合规，不另起 ThreadLocal。</p>
 *
 * @author lvpb
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface IgnoreTenant {
}
