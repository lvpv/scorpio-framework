package com.lvpb.scorpio.framework.job.spi;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 可选。覆盖默认处理器名（Spring Bean 名 / 类名首字母小写）。
 *
 * <p>也可直接 {@code @Component("orderTimeoutClose")}，效果与
 * {@code @JobHandlerAnnotation("orderTimeoutClose")} 相同。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface JobHandlerAnnotation {

    /**
     * @return 处理器名；空=不覆盖
     */
    String value() default "";
}
