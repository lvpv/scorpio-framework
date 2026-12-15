package com.lvpb.scorpio.framework.protection.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 签名验签注解（25 号 Q4——单接口开放的代码即配置形态）
 *
 * <p><b>三形态暴露</b>（共享同一验签内核）：</p>
 * <ul>
 *   <li><b>本注解</b>——方法/类级标注即受签（代码即文档——开放 Controller
 *   常见姿势）；类级=该 Controller 全部方法受签</li>
 *   <li>路径域——{@code scorpio.protection.sign.paths}（批量开放——新接口
 *   自动受签）</li>
 *   <li>编程门面——{@code SignatureService}（openapi/outbound 模块将来消费）</li>
 * </ul>
 *
 * <p><b>验签协议</b>（六要素签名串——forge plugin 层精华整套）：
 * {@code appId\ntimestamp\nnonce\nMETHOD\nURI\nsha256(body)}，HMAC-SHA256
 * + 常数时间比较（防时序侧信道）。调用方四头：X-App-Id/X-Timestamp/
 * X-Nonce/X-Signature。</p>
 *
 * <p><b>身份链注入</b>：验签成功后由拦截器把凭据 tenantId 写入 TenantContext
 * （已有租户不覆盖）。{@code SignatureService.verify} 本身不写上下文。
 * 请求上已有 {@code scorpio.protection.signature.verified} 时本拦截器跳过，避免与 open 双验耗 nonce。</p>
 *
 * @author lvpb
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Signature {
}
