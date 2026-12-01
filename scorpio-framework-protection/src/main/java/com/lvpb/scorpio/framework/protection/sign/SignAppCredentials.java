package com.lvpb.scorpio.framework.protection.sign;

import org.jspecify.annotations.Nullable;

/**
 * 签名应用凭据（25 号 Q4——密钥 + 身份链绑定）
 *
 * <p><b>双密钥轮换窗</b>：previousKey 非 null 时双密钥并存验——客户端无感
 * 切换（换钥时旧钥仍验得过；比请求头带版本号简单且不泄版本信息）。</p>
 *
 * <p><b>身份链</b>（用户场景触发——开放接口白名单放行后身份真空补链）：
 * tenantId 验签成功后由 Interceptor 注入 TenantContext；serviceUserId 作
 * 审计主体（请求属性传递——完整 UserInfo 还原归 auth 域将来增强，
 * exactIdentity 复核模式记入规格将来启用）。</p>
 *
 * @param appId         应用 ID（签名头 X-App-Id）
 * @param activeKey     当前密钥（HMAC-SHA256 密钥）
 * @param previousKey   轮换期旧密钥（null=无轮换）
 * @param tenantId      绑定租户（null=无租户绑定——TenantContext 不注入）
 * @param serviceUserId 绑定服务身份（null=无绑定——审计主体缺席）
 * @param rateLimitQps  调用方配额 QPS（28 号 open Q5——null=不限兼容无治理；
 *                      0=显式熔断该调用方；open 消费，protection 持有档案面）
 * @author lvpb
 */
public record SignAppCredentials(
        String appId,
        String activeKey,
        @Nullable String previousKey,
        @Nullable Long tenantId,
        @Nullable Long serviceUserId,
        @Nullable Integer rateLimitQps) {
}
