package com.lvpb.scorpio.framework.cache.annotation;

import com.lvpb.scorpio.framework.cache.identity.CacheScope;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级读缓存注解
 *
 * <p><b>执行顺序</b>：定义合成（类声明 + 方法 scope 覆盖）→ 身份解析（缺失→穿透
 * 不缓存）→ key 解析 → 查缓存（命中直接返回）→ miss（sync=true 单飞互斥）→
 * 执行方法 → afterCommit 回填。</p>
 *
 * <p><b>自调用盲区</b>：同类 {@code this.method()} 注解不生效（AOP 天然盲区，
 * 无编织无自救——需跨方法调用请经代理，javadoc 明示）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ScorpioCacheable {

    /**
     * 缓存名（空=类级声明唯一/首个；@Repeatable 多声明类中指定用哪个）。
     *
     * @return 缓存名（空串=类默认）
     */
    String cacheName() default "";

    /**
     * key 的 SpEL。显式写出时，同一缓存名下由调用方保证不冲突。
     *
     * @return SpEL 表达式
     */
    String key() default "";

    /**
     * 前置条件 SpEL（false 不进缓存体系直接执行）。
     *
     * @return SpEL 表达式（空=恒 true）
     */
    String condition() default "";

    /**
     * 后置排除 SpEL（#result 判断——true 不回填；如 "#result == null or #result.draft"）。
     *
     * @return SpEL 表达式（空=恒 false）
     */
    String unless() default "";

    /**
     * 击穿互斥开关（默认 true——类声明同款；重计算场景可关）。
     *
     * @return true 开启单飞
     */
    boolean sync() default true;

    /**
     * 方法级身份档。默认跟随类上的声明。
     *
     * @return 档位（UNDEFINED=跟随类声明）
     */
    CacheScope scope() default CacheScope.UNDEFINED;
}