package com.lvpb.scorpio.framework.cache.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * {@link ScorpioCacheEvict} 的 @Repeatable 容器（一次失效多缓存——Q5）。
 *
 * @author lvpb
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
