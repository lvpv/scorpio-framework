package com.lvpb.scorpio.framework.social.model;

import com.lvpb.scorpio.framework.auth.enums.ClientType;
import org.jspecify.annotations.Nullable;

/**
 * 纯 auth 社交登录建会话可选参数。
 *
 * @param tenantId       租户 ID（可空）
 * @param clientId       客户端 ID（可空）
 * @param device         端类型（可空）
 * @param timeoutSeconds 会话寿命秒（可空）
 * @author lvpb
 * @since 2026-12-10
 */
public record SocialLoginOptions(
        @Nullable Long tenantId,
        @Nullable String clientId,
        @Nullable ClientType device,
        @Nullable Long timeoutSeconds) {

    /**
     * 空选项。
     *
     * @return 全空选项
     */
    public static SocialLoginOptions empty() {
        return new SocialLoginOptions(null, null, null, null);
    }
}
