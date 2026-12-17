package com.lvpb.scorpio.framework.cache.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级写缓存注解（先执行业务再写缓存）
 *
 * <p><b>时序</b>：先执行方法 → key 解析 → <b>afterCommit</b> 写缓存（事务提交后
 * 才写——回滚不污染；无事务直行）；unless 支持 #result（方法返回值判断）。</p>
 *
 * <p>缓存定义须已在类级声明（本注解不建定义——写通道只消费既有缓存）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ScorpioCachePut {

    /**
     * 缓存名（空=类级声明唯一/首个）。
     *
     * @return 缓存名
     */
    String cacheName() default "";

    /**
     * key SpEL（空=默认材料"方法签名+全参"；可引用 #result——写后值）。
     *
     * @return SpEL 表达式
     */
    String key() default "";

    /**
     * 前置条件 SpEL（false 不写缓存只执行业务）。
     *
     * @return SpEL 表达式
     */
    String condition() default "";

    /**
     * 后置排除 SpEL（#result 判断 true 不写）。
     *
     * @return SpEL 表达式
     */
    String unless() default "";
}