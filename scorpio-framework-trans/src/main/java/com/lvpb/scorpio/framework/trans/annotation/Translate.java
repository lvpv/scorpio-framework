package com.lvpb.scorpio.framework.trans.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 类级翻译标记。仅可变 class 回填。
 *
 * <p>record 遇到后 warn 并跳过，不做 {@code Field.set}。嵌套只进入字段类型或集合元素
 * 带本注解的对象。不做 ORM 拦截翻译。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Translate {

    /**
     * @return false 时当前类不翻译
     */
    boolean enabled() default true;
}
