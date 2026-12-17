package com.lvpb.scorpio.framework.cache.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * {@link ScorpioCacheEvict} 的 @Repeatable 容器（一次失效多缓存）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ScorpioCacheEvicts {

    /**
     * 多失效声明聚合。
     *
     * @return 声明集
     */
    ScorpioCacheEvict[] value();
}