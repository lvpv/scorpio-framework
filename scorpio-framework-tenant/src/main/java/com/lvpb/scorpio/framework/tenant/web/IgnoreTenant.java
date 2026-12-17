package com.lvpb.scorpio.framework.tenant.web;

import com.lvpb.scorpio.framework.tenant.context.TenantIgnoreScope;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 越租户注解：标注的执行段跳过租户行过滤。
 *
 * <p>切面内部走 {@link TenantIgnoreScope}（唯一合法越租户通道）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface IgnoreTenant {
}
