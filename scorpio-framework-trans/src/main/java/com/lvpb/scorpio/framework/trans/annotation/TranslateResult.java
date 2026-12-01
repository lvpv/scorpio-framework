package com.lvpb.scorpio.framework.trans.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级翻译注解（33 号 Q2——AOP 切返回值）。
 *
 * <p><b>三分派</b>（直接 instanceof 不反射猜——免疫 forge 问题 6）：
 * 单对象 / Iterable（List 等）/ {@code PageResult}（core 既有分页模型，
 * 取 {@code getList()}）。翻译失败 fail-open 不炸主查询（Q7）。</p>
 *
 * @author lvpb
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface TranslateResult {

    /**
     * 是否启用当前方法返回值的翻译。
     *
     * @return true 启用
     */
    boolean enabled() default true;
}
