package com.lvpb.scorpio.framework.core.spi;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 模块 SPI 依赖声明。标在装配类上，由 {@link SpiContractVerifier} 校验。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface RequireSpi {

    Class<?>[] value() default {};

    Class<?>[] optional() default {};
}
