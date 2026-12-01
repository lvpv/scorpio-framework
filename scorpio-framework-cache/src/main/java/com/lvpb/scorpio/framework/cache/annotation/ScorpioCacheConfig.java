package com.lvpb.scorpio.framework.cache.annotation;

import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.cache.store.CacheMode;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 类级缓存策略声明（24 号 Q5——定义即策略唯一源，@Repeatable 多缓存声明）
 *
 * <p><b>权威语义</b>：本注解声明的八属性即该缓存全部策略（Q8 单源纪律——无 yml
 * 覆盖、无运行时覆写）；方法注解仅可覆盖 scope（@ScorpioCacheable 的 scope 属性），
 * 其余以本声明为准。同类多缓存（如全局配置+租户配置并存）用 @Repeatable 声明
 * 多份，方法注解的 cacheName 指向其一。</p>
 *
 * <p><b>使用约束</b>：仅标<b>实现类</b>（@Repeatable/@Inherited 不含接口——
 * 接口声明静默失效，forge 坑 4 前车之鉴，javadoc 明示）；缓存名模式
 * {@code [a-zA-Z0-9] 开头 2~128 位}；MULTI 模式启动校验 localTtl≤redisTtl。</p>
 *
 * <p><b>TTL 格式</b>：字符串（注解不支持 Duration）——{@code 24h}/{@code 30m}/
 * {@code 30s}，Spring DurationStyle 解析（yml spring 官方风格；Duration.parse
 * 不认此格式）。</p>
 *
 * <p>领域注解不带品牌前缀（12 号命名基线）。</p>
 *
 * @author lvpb
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(ScorpioCacheConfigs.class)
public @interface ScorpioCacheConfig {

    /**
     * 缓存名（定义身份——须匹配 [a-zA-Z0-9][a-zA-Z0-9:._-]{1,127}）。
     *
     * @return 缓存名
     */
    String name();

    /**
     * 身份隔离档（默认 TENANT——Q4 三档）。
     *
     * @return 档位
     */
    CacheScope scope() default CacheScope.TENANT;

    /**
     * 存储模式（默认 REDIS——06 号"REDIS 模式默认"宪法）。
     *
     * @return 模式
     */
    CacheMode mode() default CacheMode.REDIS;

    /**
     * L2 TTL（默认 30m——Redis per-entry TTL）。
     *
     * @return TTL 字符串
     */
    String redisTtl() default "30m";

    /**
     * L1 TTL（默认 60s——MULTI/LOCAL 用；MULTI 强制 ≤ redisTtl）。
     *
     * @return TTL 字符串
     */
    String localTtl() default "60s";

    /**
     * L1 容量（默认 1000——Caffeine maximumSize）。
     *
     * @return 容量
     */
    long localMaxSize() default 1000;

    /**
     * 空值保护开关（默认 false 显式开——Q3：字典 null 大概率真没配置，全量
     * null 信封徒增内存；攻击面场景业务显式声明）。
     *
     * @return true 开启空值缓存
     */
    boolean cacheNull() default false;

    /**
     * 空值信封 TTL（默认 30s——cacheNull 开启时防穿透短占位）。
     *
     * @return TTL 字符串
     */
    String nullTtl() default "30s";

    /**
     * （无 sync 属性——击穿互斥为方法级属性：@ScorpioCacheable.sync 默认 true，
     * 编程注册路径经 CacheDefinition.sync；Q5 终稿类声明不含 sync 单一来源原则）。
     */
}
