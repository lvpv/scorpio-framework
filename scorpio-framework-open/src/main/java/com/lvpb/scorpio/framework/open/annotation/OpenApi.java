package com.lvpb.scorpio.framework.open.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 开放接口声明（28 号 Q3——类/方法级，静态声明的主体形态）
 *
 * <p><b>参数缺省哲学</b>（fail-clocked 缺省全防线）：声明即默认全链生效——
 * 降级必须显式书写（写 false 的那一刻业务知道自己在放开什么）；幂等是
 * opt-in（要求调用方带 Idempotency-Key 头，强开会让没准备的调用方全失败）。</p>
 *
 * <p><b>声明链</b>：注解命中的方法自动并入 auth 白名单第四级（免登录校验≠
 * 免防线）；运行时行为可被 OpenApiPolicyStore 动态覆盖（裁决序：动态&gt;注解&gt;路径）。</p>
 *
 * <p><b>双声明去重</b>：类级标注+方法级标注=方法级参数胜出；注解命中优先于
 * 配置路径（paths）命中——同一方法双声明不叠加不双验。</p>
 *
 * @author lvpb
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface OpenApi {

    /**
     * 验签+防重放防线（protection SignatureService 复用——28 号 Q2）
     *
     * @return true 启用（缺省——全防线 fail-closed）；false 显式降级（公开查询类）
     */
    boolean sign() default true;

    /**
     * 幂等防线（Idempotency-Key 头 + 锁串行 + 快照回放——Q4；opt-in）
     *
     * @return false 缺省（调用方未约定键的场景）；true 启用（要求调用方必带头）
     */
    boolean idempotent() default false;

    /**
     * 调用方配额限流（凭据 rateLimitQps 档案 + protection RateLimitService 执行——Q5）
     *
     * @return true 缺省（平台自保默认开）
     */
    boolean rateLimit() default true;

    /**
     * 调用审计（mq RELIABLE 事件 + slf4j 双轨——Q6；观测件 fail-open）
     *
     * @return true 缺省（记录默认在，关是显式）
     */
    boolean audit() default true;
}
