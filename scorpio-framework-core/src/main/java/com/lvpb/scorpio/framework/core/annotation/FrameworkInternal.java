package com.lvpb.scorpio.framework.core.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 框架内部 API。业务包调用由 ArchUnit 阻断。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE, ElementType.FIELD, ElementType.CONSTRUCTOR})
public @interface FrameworkInternal {

    String value() default "";
}
