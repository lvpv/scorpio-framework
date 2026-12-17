package com.lvpb.scorpio.framework.cache.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * {@link ScorpioCacheConfig} 的 @Repeatable 容器（同类多缓存声明）。
 *
 * <p>使用姿势：类上重复标注 @ScorpioCacheConfig 即自动经本容器聚合，无需手写。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ScorpioCacheConfigs {

    /**
     * 多缓存声明聚合。
     *
     * @return 声明集
     */
    ScorpioCacheConfig[] value();
}