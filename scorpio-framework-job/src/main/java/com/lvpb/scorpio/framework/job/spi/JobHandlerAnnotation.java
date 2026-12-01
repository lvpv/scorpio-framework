package com.lvpb.scorpio.framework.job.spi;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 任务处理器注解（30 号 Q1——@JobHandler("code") 声明式注册）。
 *
 * <p>两种注册形态等价：本注解标注 + 实现类注册为 Spring Bean；或直接实现
 * {@link JobHandler} 接口（code() 方法即注册键）。注解值优先于方法返回值
 * （注解显式性优先）。</p>
 *
 * @author lvpb
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface JobHandlerAnnotation {

    /**
     * 处理器 code（空=取 JobHandler.code() 返回值）。
     *
     * @return code
     */
    String value() default "";
}
