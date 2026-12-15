package com.lvpb.scorpio.framework.protection.sign;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import org.jspecify.annotations.Nullable;

/**
 * 验签结果（25 号 Q4——凭据 + 身份链注入载体）
 *
 * <p>{@link SignatureService#verify} 不写 TenantContext。
 * {@code tenantIdInjected} 由 verify 固定为 false；拦截器在成功后续写租户
 * （已有租户不覆盖）。本 record 携带凭据供调用方写身份。</p>
 *
 * @param credentials 验证通过的凭据
 * @param tenantIdInjected verify 恒为 false；调用方自行注入后不必回写本标志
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
