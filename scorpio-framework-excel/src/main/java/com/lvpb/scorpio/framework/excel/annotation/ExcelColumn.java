package com.lvpb.scorpio.framework.excel.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 导出列注解（32 号 Q3——注解式静态导出的列声明，参数面 forge 级吸收）。
 *
 * @author lvpb
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ExcelColumn {

    /**
     * 列名（表头显示——空取字段名）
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
     * 数字格式
     */
    String numberFormat() default "";

    /**
     * 字典类型（DICT 翻译——ExcelDictProvider）
     */
    String dictType() default "";

    /**
     * 脱敏类型（mask-enabled 开启时经 crypto DesensitizeService 生效）
     */
    String maskType() default "";

    /**
     * 字段权限码（permission-enabled 开启时校验）
     */
    String permissionCode() default "";
}
