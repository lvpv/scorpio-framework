package com.lvpb.scorpio.framework.excel.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 导出列。字段权限不在此裁剪。{@link #maskType()} 非空时必须脱敏成功，否则导出失败。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ExcelColumn {

    /**
     * 表头名（空则取字段名）
     */
    String value() default "";

    /**
     * 列宽
     */
    int width() default 20;

    /**
     * 列序（升序）
     */
    int order() default Integer.MAX_VALUE;

    /**
     * 是否导出
     */
    boolean export() default true;

    /**
     * 日期格式
     */
    String dateFormat() default "yyyy-MM-dd HH:mm:ss";

    /**
     * 数字格式提示
     */
    String numberFormat() default "";

    /**
     * 字典类型
     */
    String dictType() default "";

    /**
     * 脱敏类型。非空则 crypto 必须在场且脱敏成功。
     */
    String maskType() default "";

    /**
     * 按长整型文本写出。Long / BigInteger 字段即使不标也会按文本写出。
     */
    boolean longText() default false;
}
