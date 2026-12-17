package com.lvpb.scorpio.framework.plugin.feature;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 功能门禁声明。HTTP 与 AOP 由本模块在对应类存在时装配；Job 与 MQ 由各自模块在注册期调用 {@link FeatureGateChecker}。
  * @author lvpb
 * @since 2026-12-02
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface RequiresFeature {

    /**
     * @return 功能码
     */
    String value();
}
