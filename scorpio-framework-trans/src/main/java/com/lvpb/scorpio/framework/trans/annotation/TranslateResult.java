package com.lvpb.scorpio.framework.trans.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法返回值翻译。先拆 {@code ActionResult.data}，再翻 {@code PageResult}、
 * {@code Iterable} 和带 {@link Translate} 的对象。拆完仍不认识则 warn。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface TranslateResult {

    /**
     * @return false 时不翻译该返回值
     */
    boolean enabled() default true;
}
