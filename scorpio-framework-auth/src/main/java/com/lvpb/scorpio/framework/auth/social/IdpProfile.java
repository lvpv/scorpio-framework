package com.lvpb.scorpio.framework.auth.social;

import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * IdP 平台配置 Profile（17 号规格 Q-A12——不引 JustAuth 的配置驱动方案）
 *
 * <p>每个社交平台一份：授权三 URL + 凭证 + 用户字段映射。平台差异全部
 * 在 Profile 层终结——机制层 SocialLoginTemplate 通用 OAuth2 授权码流程
 * 零分支。微信类差异大只给模板（17 号裁决）。</p>
 *
 * @param platform        平台标识
 * @param authorizeUrl    授权码端点
 * @param tokenUrl        token 换取端点
 * @param userInfoUrl     用户信息端点
 * @param clientId        应用 ID
 * @param clientSecret    应用密钥
 * @param openIdField     openId 在响应 JSON 中的路径（如 "openid" / "user_info.openid"）
 * @param unionIdField    unionId 路径（可空——平台不支持）
 * @param nicknameField   昵称路径（可空）
 * @param avatarField     头像路径（可空）
 * @param scopeParam      scope 参数名（如 "scope"——默认 oauth2 标准）
 * @param extraTokenParams token 换取的额外参数（钉钉 corpid 等特例——可空 Map）
 */
public record IdpProfile(
        @NonNull SocialPlatform platform,
        @NonNull String authorizeUrl,
        @NonNull String tokenUrl,
        @NonNull String userInfoUrl,
        @NonNull String clientId,
        @NonNull String clientSecret,
        @NonNull String openIdField,
        @Nullable String unionIdField,
        @Nullable String nicknameField,
        @Nullable String avatarField,
        @Nullable String scopeParam,
        @Nullable Map<String, String> extraTokenParams) {

    /**
     * 简化工厂（标准 OAuth2 形态——scope 参数名默认 "scope"）。
     */
    public static IdpProfile of(SocialPlatform platform, String authorizeUrl, String tokenUrl,
                                 String userInfoUrl, String clientId, String clientSecret,
                                 String openIdField) {
        return new IdpProfile(platform, authorizeUrl, tokenUrl, userInfoUrl,
                clientId, clientSecret, openIdField, null, null, null, "scope", null);
    }
}
