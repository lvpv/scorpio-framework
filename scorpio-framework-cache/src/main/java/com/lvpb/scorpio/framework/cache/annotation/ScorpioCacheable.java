package com.lvpb.scorpio.framework.cache.annotation;

import com.lvpb.scorpio.framework.cache.identity.CacheScope;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级读缓存注解（24 号 Q5——Cacheable 语义 + forge 三缺口补齐）
 *
 * <p><b>执行顺序</b>：定义合成（类声明 + 方法 scope 覆盖）→ 身份解析（缺失→穿透
 * 不缓存）→ key 解析 → 查缓存（命中直接返回）→ miss（sync=true 单飞互斥）→
 * 执行方法 → afterCommit 回填。</p>
 *
 * <p><b>补齐 forge 三缺口</b>（Spring 有而 forge 无）：condition（SpEL 前置——
 * false 直接穿透不进缓存体系）、unless（SpEL 后置——#result 判断 true 不回填）、
 * sync（击穿互斥——默认 true 走类声明）。</p>
 *
 * <p><b>自调用盲区</b>：同类 {@code this.method()} 注解不生效（AOP 天然盲区，
 * 无编织无自救——需跨方法调用请经代理，javadoc 明示）。</p>
 *
 * @author lvpb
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
     * key SpEL（空=默认材料"方法签名+全参"——修 forge 撞 key 坑；显式声明时
     * 同 cacheName 下自负唯一性）。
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
     * 身份档方法级覆盖（默认 UNDEFINED=跟随类声明；Q4 裁决的"类默认+方法覆盖"
     * 合成位——注解枚举属性无法 null，哨兵表达未指定态）。
     *
     * @return 档位（UNDEFINED=跟随类声明）
     */
    CacheScope scope() default CacheScope.UNDEFINED;
}
