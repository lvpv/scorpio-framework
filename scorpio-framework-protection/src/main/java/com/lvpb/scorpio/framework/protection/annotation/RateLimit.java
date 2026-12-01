package com.lvpb.scorpio.framework.protection.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 限流注解（25 号 Q6——分布式令牌桶 + 双坑治理）
 *
 * <p><b>语义</b>：窗口内全实例共享 permits 次（RRateLimiter OVERALL——跨实例
 * 合并计数）；key 维度四档：全局方法级（默认）/ 按 IP（防刷）/ 按用户 /
 * 按租户（多租户配额）。</p>
 *
 * <p><b>桶治理双坑修法</b>（forge 坑 17）：</p>
 * <ul>
 *   <li>参数漂移：桶 key digest 含方法签名+注解参数+key 材料——<b>改参即换桶</b>
 *   （不需要热调老桶——限流参数单源=注解，Q8 纪律）</li>
 *   <li>动态桶无界堆积：trySetRate 返回 true（新建桶）时补 expire(window×4)——
 *   空闲桶自动消亡；静态桶数量=方法数天然有界</li>
 * </ul>
 *
 * <p><b>fail 语义</b>（Q6 裁决）：fail-closed 统一——Redis 故障时拒绝（503）
 * 而非放行。理由：scorpio 的 Redis 是全系统命脉（session/cache/幂等全在），
 * Redis 挂时系统本已大面积不可用，限流 fail-open=带病运行。</p>
 *
 * @author lvpb
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    /**
     * 窗口内允许次数。
     *
     * @return 次数
     */
    int permits() default 100;

    /**
     * 窗口（DurationStyle 格式）。
     *
     * @return 窗口
     */
    String window() default "1m";

    /**
     * 维度 SpEL（空=全局方法级——所有人共享额度；预置变量：#ip（防刷）/
     * #userId（按用户配额）/ #tenantId（按租户配额））。
     *
     * @return SpEL 表达式
     */
    String key() default "";

    /**
     * 超限文案。
     *
     * @return 文案
     */
    String message() default "请求过于频繁，请稍后重试";
}
