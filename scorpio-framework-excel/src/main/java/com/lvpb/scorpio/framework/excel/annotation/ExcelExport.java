package com.lvpb.scorpio.framework.excel.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 导出注解（注解式静态导出：VO 类级声明）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ExcelExport {

    /**
     * Sheet 名（空取类简单名）
     */
    String sheetName() default "";

    /**
     * 文件名（不含扩展名——空取类简单名+时间戳）
     */
    String fileName() default "";
}
