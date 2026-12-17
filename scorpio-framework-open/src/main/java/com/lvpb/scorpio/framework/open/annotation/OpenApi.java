package com.lvpb.scorpio.framework.open.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 开放接口声明（类/方法级；方法级整颗胜出）。
 *
 * <p><b>免登录</b>：扫描到的 HTTP 方法 + Spring 路径模式会贡献给 auth 的可变白名单
 * （请求期再匹配，含 {@code {var}}）。机器调用不靠浏览器登录态。无 auth 模块时跳过贡献，
 * 验签仍由本模块执行。免登录不等于免防线。</p>
 *
 * <p><b>{@code sign=false}</b>：匿名公开。忽略 {@code X-App-Id}，不查凭据，不写
 * TenantContext / ExecutionIdentity。请同时写 {@code rateLimit=false}
 * （免签默认不限流）；幂等不能与免签同时打开。</p>
 *
 * <p><b>{@code sign=true}</b>（缺省）：缺头或验签失败 401。验签成功后写入
 * {@code ActorType.OPENAPI}、凭据租户与 serviceUserId，请求结束成对清除。
 * 签名材料中的 uri 含规范化 query。</p>
 *
 * <p><b>参数缺省</b>：验签与限流缺省开启（放开必须显式写 false）；幂等 opt-in。
 * 运行时行为可被 OpenApiPolicyStore 覆盖（动态 &gt; 注解 &gt; 配置路径）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface OpenApi {

    /**
     * 验签 + 防重放（protection SignatureService）。
     *
     * @return true 启用（缺省）；false 匿名公开
     */
    boolean sign() default true;

    /**
     * 幂等（Filter 级 HTTP 响应快照；要求已验签 appId + Idempotency-Key）。
     *
     * @return false 缺省；true 启用（不能与 sign=false 同时开）
     */
    boolean idempotent() default false;

    /**
     * 调用方配额。免签接口请显式 false；若仍为 true 且有 qps，按 anonymous + 路由限流。
     *
     * @return true 缺省（签名接口的平台自保）
     */
    boolean rateLimit() default true;

    /**
     * 调用审计（进入开放链即开槽；拒绝也记元数据）。
     *
     * @return true 缺省
     */
    boolean audit() default true;
}
