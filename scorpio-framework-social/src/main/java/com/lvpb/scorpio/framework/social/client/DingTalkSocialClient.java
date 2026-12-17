package com.lvpb.scorpio.framework.social.client;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.social.constant.DingTalkSocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.model.SocialPlatformConfig;
import com.lvpb.scorpio.framework.social.model.SocialProfile;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.springframework.util.StringUtils;

/**
 * 钉钉开放平台 OAuth2（授权码 → userAccessToken → 用户信息）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class DingTalkSocialClient extends AbstractSocialClient {

    /**
     * 返回社交平台。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public @NonNull SocialPlatform platform() {
        return SocialPlatform.DINGTALK;
    }

    /**
     * 拼出跳转到身份提供方的授权地址。
     *
     * {@inheritDoc}
     *
     * @param config 配置
     * @param state 状态
     * @return 文本
     */
    @Override
    public @NonNull String buildAuthorizeUrl(@NonNull SocialPlatformConfig config, @NonNull String state) {
        Map<String, String> extra = new LinkedHashMap<>(2);
        extra.put(SocialConstants.Param.SCOPE, DingTalkSocialConstants.SCOPE_OPENID);
        extra.put(DingTalkSocialConstants.Query.PROMPT, DingTalkSocialConstants.PROMPT_CONSENT);
        return buildOAuthAuthorizeUrl(config, DingTalkSocialConstants.DEFAULT_AUTHORIZE_URL, state, extra);
    }

    /**
     * 用授权码换访问令牌。
     *
     * {@inheritDoc}
     *
     * @param config 配置
     * @param code 编码
     * @return 结果
     */
    @Override
    public @NonNull SocialProfile exchangeCode(@NonNull SocialPlatformConfig config, @NonNull String code) {
        requireConfig(config);
        if (!StringUtils.hasText(code)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "缺少授权码");
        }
        String tokenUrl = urlOrDefault(config.tokenUrl(), DingTalkSocialConstants.DEFAULT_TOKEN_URL);
        String userInfoUrl = urlOrDefault(config.userInfoUrl(), DingTalkSocialConstants.DEFAULT_USERINFO_URL);

        Map<String, Object> tokenBody = SocialHttp.mapOf(
                DingTalkSocialConstants.TokenBody.CLIENT_ID, config.clientId(),
                DingTalkSocialConstants.TokenBody.CLIENT_SECRET, config.clientSecret(),
                DingTalkSocialConstants.TokenBody.CODE, code.trim(),
                DingTalkSocialConstants.TokenBody.GRANT_TYPE,
                SocialConstants.Param.GRANT_TYPE_AUTHORIZATION_CODE);
        String tokenResp = SocialHttp.postJson(tokenUrl, tokenBody, httpTimeoutMs(config));
        Map<String, Object> tokenJson = SocialHttp.parseObject(tokenResp);
        String accessToken = firstNonBlank(
                SocialHttp.str(tokenJson, SocialConstants.Field.ACCESS_TOKEN_CAMEL),
                SocialHttp.str(tokenJson, SocialConstants.Field.ACCESS_TOKEN));
        if (!StringUtils.hasText(accessToken)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "钉钉换 token 失败: " + tokenResp);
        }

        Map<String, String> headers = Map.of(DingTalkSocialConstants.HEADER_ACCESS_TOKEN, accessToken);
        String userResp = SocialHttp.get(userInfoUrl, headers, null, httpTimeoutMs(config));
        Map<String, Object> userJson = SocialHttp.parseObject(userResp);
        String openId = firstNonBlank(
                SocialHttp.str(userJson, SocialConstants.Field.OPEN_ID),
                SocialHttp.str(userJson, SocialConstants.Field.OPENID),
                SocialHttp.str(userJson, SocialConstants.Field.UNION_ID));
        if (!StringUtils.hasText(openId)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "钉钉用户信息缺 openId: " + userResp);
        }
        return new SocialProfile(
                platform(),
                openId,
                SocialHttp.str(userJson, SocialConstants.Field.UNION_ID),
                firstNonBlank(
                        SocialHttp.str(userJson, DingTalkSocialConstants.User.NICK),
                        SocialHttp.str(userJson, SocialConstants.Field.NAME)),
                SocialHttp.str(userJson, DingTalkSocialConstants.User.AVATAR_URL),
                null);
    }
}
