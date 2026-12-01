package com.lvpb.scorpio.framework.protection.annotation;

import com.lvpb.scorpio.framework.protection.idempotent.IdempotentStrategy;
import com.lvpb.scorpio.framework.protection.key.ProtectionScope;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 幂等防重注解（25 号 Q3 定稿——三策略 + 七处 forge 语义修正）
 *
 * <p><b>三策略</b>：</p>
 * <ul>
 *   <li>{@link IdempotentStrategy#STRICT}——短窗防重：执行中互斥（watchdog）+
 *   成功后 window 秒执行标记，窗口内重复直接拒 429（防双击）</li>
 *   <li>{@link IdempotentStrategy#RETURN_CACHE}——结果回放：重复请求回放首次
 *   成功结果（按方法返回类型保真反序列化）；<b>失败不缓存不回放</b>（"失败重试
 *   是新请求"——修 forge 回放旧失败的业务事故源）</li>
 *   <li>{@link IdempotentStrategy#TOKEN_REQUIRED}——Token 前置：前端先取
 *   Token 提交时原子消费，消费失败 400；消费成功委托 RETURN_CACHE</li>
 * </ul>
 *
 * <p><b>scope 身份隔离</b>（Q3 增量）：多租户下幂等 key 带身份段——A 租户与
 * B 租户同参提交不是重复；防双击语义主体是"这个用户这个操作"故默认
 * TENANT_USER。身份缺失 → <b>穿透</b>（不防护不降级共享——fail-safe）。</p>
 *
 * <p><b>与 cache 击穿互斥的边界</b>：幂等锁是"防重复执行"的正确性件（等待短、
 * 冲突即拒）；cache SingleFlight 是"回填去重"的性能件（等待回填）——语义不同
 * 各自内聚，不共享实现。</p>
 *
 * <p>自调用盲区：同类 this.method() 注解不生效（AOP 天然盲区，无编织无自救）。</p>
 *
 * @author lvpb
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {

    /**
     * key SpEL（空=默认材料"方法签名+参数规范化 JSON"——四注解共享内核；
     * 预置变量 #ip/#userId/#tenantId 可用）。
     *
     * @return SpEL 表达式
     */
    String key() default "";

    /**
     * 策略（默认结果回放）。
     *
     * @return 策略
     */
    IdempotentStrategy strategy() default IdempotentStrategy.RETURN_CACHE;

    /**
     * 身份隔离档（默认 TENANT_USER——防双击的语义主体；批量/后台任务可配
     * GLOBAL/TENANT）。
     *
     * @return 档位
     */
    ProtectionScope scope() default ProtectionScope.TENANT_USER;

    /**
     * STRICT 防重窗口（成功后 N 内重复拒——执行标记 TTL；从成功时刻起算，
     * 修 forge"锁过期=窗口"的语义模糊）。
     *
     * @return 窗口（DurationStyle：5s/1m）
     */
    String window() default "5s";

    /**
     * RETURN_CACHE 回放 TTL（成功结果的缓存时长）。
     *
     * @return TTL
     */
    String cacheExpire() default "1h";

    /**
     * 成功后清理（默认 false 保留防重态；true=一次性操作——成功即删标记/缓存）。
     *
     * @return true 清理
     */
    boolean deleteKeyAfterSuccess() default false;

    /**
     * 拒绝文案（STRICT 窗口拒/TOKEN 无效时使用——RETURN_CACHE 并发冲突固定文案）。
     *
     * @return 文案
     */
    String message() default "请勿重复提交";
}
