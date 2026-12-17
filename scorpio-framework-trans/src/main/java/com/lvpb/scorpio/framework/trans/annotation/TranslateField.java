package com.lvpb.scorpio.framework.trans.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 字段翻译。{@code dictType} 与 {@code type} 二选一；都空且源字段是枚举时走枚举直译。
 *
 * <p>{@code target} 空则推导：末尾 Id/Code 剥掉加 Name，其余追加 Name。
 * {@code maskType} 非空时脱敏必须成功，否则失败，不回落明文。不做字段权限判断。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface TranslateField {

    /**
     * @return 字典类型；空表示不用字典
     */
    String dictType() default "";

    /**
     * @return 展示名类型；空表示不用展示名
     */
    String type() default "";

    /**
     * @return 目标字段；空表示按字段名推导
     */
    String target() default "";

    /**
     * @return 多值分隔符；空表示单值
     */
    String joinSeparator() default "";

    /**
     * @return 脱敏类型；空表示不脱敏
     */
    String maskType() default "";
}
