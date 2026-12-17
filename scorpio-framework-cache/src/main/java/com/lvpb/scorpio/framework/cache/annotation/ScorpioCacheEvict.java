package com.lvpb.scorpio.framework.cache.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 方法级缓存失效注解（@Repeatable 一次失效多缓存）
 *
 * <p><b>时序</b>：先执行业务方法 → <b>afterCommit</b> 失效（写库成功才清缓存——
 * 回滚不动缓存）；MULTI 模式失效自动广播全网清 L1。</p>
 *
 * <p><b>多缓存失效</b>：写操作影响多个缓存（如改字典同时影响 dict 与 dict-tree）
 * 时同类重复标注本注解——@Repeatable 聚合，逐个失效。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(ScorpioCacheEvicts.class)
public @interface ScorpioCacheEvict {

    /**
     * 缓存名（空=类级声明唯一/首个）。
     *
     * @return 缓存名
     */
    String cacheName() default "";

    /**
     * 失效 key SpEL（与 allEntries 互斥——key 优先）。
     *
     * @return SpEL 表达式
     */
    String key() default "";

    /**
     * 整缓存清空（key 为空且本值为 true 时 clear——MULTI 广播 key=null 消息）。
     *
     * @return true 清空整缓存
     */
    boolean allEntries() default false;
}