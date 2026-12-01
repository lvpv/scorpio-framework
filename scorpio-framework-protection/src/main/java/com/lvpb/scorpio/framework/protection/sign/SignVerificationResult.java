package com.lvpb.scorpio.framework.protection.sign;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import org.jspecify.annotations.Nullable;

/**
 * 验签结果（25 号 Q4——凭据 + 身份链注入载体）
 *
 * <p>验证成功后凭据中的 tenantId 已由验签层注入 TenantContext（Interceptor
 * 层——材料验过即注入，后续数据权限/缓存身份段全链路正确）；本 record 同时
 * 携带原始凭据供调用方进一步消费（serviceUserId 审计传递等）。</p>
 *
 * @param credentials 验证通过的凭据
 * @param tenantIdInjected 是否注入了 TenantContext（false=凭据无 tenantId 绑定
 *                          或已有租户上下文不覆盖——幂等语义：已登录用户调用
 *                          签名接口时保留原租户身份）
 * @author lvpb
 */
public record SignVerificationResult(
        SignAppCredentials credentials,
        boolean tenantIdInjected) {

    /**
     * 绑定租户 ID（便捷取值——null=无绑定）。
     *
     * @return 租户 ID
     */
    public @Nullable Long tenantId() {
        return credentials.tenantId();
    }

    /**
     * 绑定服务用户 ID（审计主体——null=无绑定）。
     *
     * @return 服务用户 ID
     */
    public @Nullable Long serviceUserId() {
        return credentials.serviceUserId();
    }

    /**
     * 便捷工厂（TenantContext 注入已由验签层完成——此处仅记录注入态）。
     *
     * @param credentials 凭据
     * @return 验签结果
     */
    public static SignVerificationResult success(SignAppCredentials credentials) {
        return new SignVerificationResult(credentials,
                ObjectUtil.isNotNull(TenantContext.getTenantId()));
    }
}
