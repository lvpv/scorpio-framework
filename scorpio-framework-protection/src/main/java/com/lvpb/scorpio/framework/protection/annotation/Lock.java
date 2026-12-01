package com.lvpb.scorpio.framework.protection.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 业务互斥锁注解（25 号 Q7——watchdog 纪律 + 单实例降级）
 *
 * <p><b>语义</b>：同一 key 的方法执行串行（业务互斥——数据一致性优先）；
 * waitTime 内未获锁抛 409；<b>watchdog 自动续期</b>（方法多长锁多长）——
 * 不暴露 leaseTime（forge 坑 6：显式租约杀 watchdog 造成互斥破洞）。</p>
 *
 * <p><b>Redis 缺席降级</b>：本地 ReentrantLock——单实例部署互斥语义完整
 * （JVM 内闭合），优于 fail-closed 拒绝。</p>
 *
 * <p><b>与幂等的边界</b>（25 号 Q3/Q7）：幂等锁是"防重复执行的内部件"（幂等
 * 键即锁键）；本注解是"业务互斥通用件"——两把锁键空间独立，一个方法可同时
 * @Idempotent + @Lock（防重 + 互斥两个语义层不冲突）。</p>
 *
 * <p><b>慢锁告警</b>：持有超 30s WARN（watchdog 防超时破洞但防不了挂死——
 * 死循环场景锁永不释放，告警可见不阻断）。</p>
 *
 * @author lvpb
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Lock {

    /**
     * 互斥键 SpEL（空=默认材料"方法签名+参数规范化 JSON"；预置变量
     * #ip/#userId/#tenantId 可用于拼业务维度）。
     *
     * @return SpEL 表达式
     */
    String key() default "";

    /**
     * 抢锁等待窗（超时 409）。
     *
     * @return 等待窗
     */
    String waitTime() default "3s";

    /**
     * 409 文案。
     *
     * @return 文案
     */
    String message() default "操作冲突，请稍后重试";
}
