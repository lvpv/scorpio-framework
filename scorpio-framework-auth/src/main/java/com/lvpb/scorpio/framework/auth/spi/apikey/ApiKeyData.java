package com.lvpb.scorpio.framework.auth.spi.apikey;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * API Key 数据载体（业务 SPI 回源，不外泄 Sa-Token ApiKeyModel）。
 *
 * @param apiKey           key 值（前缀跟 {@code sa-token.api-key.prefix}，官方默认 AK-）
 * @param loginId 绑定的用户/服务账号 ID
 * @param title            名称
 * @param scopes           权限范围
 * @param isValid          是否有效
 * @param actorType        形态声明（USER / SERVICE，可空）
 * @param expiresTimeEpoch 过期时间戳毫秒；null / 负值 = 永不过期（对齐官方 NEVER_EXPIRE）
 *
 * @author lvpb
 * @since 2026-12-02
 */
public record ApiKeyData(
        String apiKey,
        String loginId,
        String title,
        List<String> scopes,
        boolean isValid,
        @Nullable String actorType,
        @Nullable Long expiresTimeEpoch) {

    /** 永不过期的便捷构造。 */
    public static ApiKeyData of(
            String apiKey,
            String loginId,
            String title,
            List<String> scopes,
            boolean isValid,
            @Nullable String actorType) {
        return new ApiKeyData(apiKey, loginId, title, scopes, isValid, actorType, null);
    }
}
