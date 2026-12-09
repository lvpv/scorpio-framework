package com.lvpb.scorpio.framework.social.client;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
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

/**
 * 钉钉开放平台 OAuth2（授权码 → userAccessToken → 用户信息）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class DingTalkSocialClient extends AbstractSocialClient {

    @Override
    public @NonNull SocialPlatform platform() {
        return SocialPlatform.DINGTALK;
    }

    @Override
    public @NonNull String buildAuthorizeUrl(@NonNull SocialPlatformConfig config, @NonNull String state) {
        Map<String, String> extra = new LinkedHashMap<>(2);
        extra.put(SocialConstants.Param.SCOPE, DingTalkSocialConstants.SCOPE_OPENID);
        extra.put(DingTalkSocialConstants.Query.PROMPT, DingTalkSocialConstants.PROMPT_CONSENT);
        return buildOAuthAuthorizeUrl(config, DingTalkSocialConstants.DEFAULT_AUTHORIZE_URL, state, extra);
    }

    @Override
    public @NonNull SocialProfile exchangeCode(@NonNull SocialPlatformConfig config, @NonNull String code) {
        requireConfig(config);
        if (StrUtil.isBlank(code)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "缺少授权码");
        }
        String tokenUrl = urlOrDefault(config.tokenUrl(), DingTalkSocialConstants.DEFAULT_TOKEN_URL);
        String userInfoUrl = urlOrDefault(config.userInfoUrl(), DingTalkSocialConstants.DEFAULT_USERINFO_URL);

        JSONObject tokenBody = JSONUtil.createObj()
                .set(DingTalkSocialConstants.TokenBody.CLIENT_ID, config.clientId())
                .set(DingTalkSocialConstants.TokenBody.CLIENT_SECRET, config.clientSecret())
                .set(DingTalkSocialConstants.TokenBody.CODE, code.trim())
                .set(
                        DingTalkSocialConstants.TokenBody.GRANT_TYPE,
                        SocialConstants.Param.GRANT_TYPE_AUTHORIZATION_CODE);
        String tokenResp;
        try (HttpResponse tokenHttp = HttpRequest.post(tokenUrl)
                .header(SocialConstants.Header.CONTENT_TYPE, SocialConstants.Header.APPLICATION_JSON)
                .body(tokenBody.toString())
                .timeout(httpTimeoutMs(config))
                .execute()) {
            tokenResp = tokenHttp.body();
        }
        JSONObject tokenJson = JSONUtil.parseObj(tokenResp);
        String accessToken = firstNonBlank(
                tokenJson.getStr(SocialConstants.Field.ACCESS_TOKEN_CAMEL),
                tokenJson.getStr(SocialConstants.Field.ACCESS_TOKEN));
        if (StrUtil.isBlank(accessToken)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "钉钉换 token 失败: " + tokenResp);
        }

        String userResp;
        try (HttpResponse userHttp = HttpRequest.get(userInfoUrl)
                .header(DingTalkSocialConstants.HEADER_ACCESS_TOKEN, accessToken)
                .timeout(httpTimeoutMs(config))
                .execute()) {
            userResp = userHttp.body();
        }
        JSONObject userJson = JSONUtil.parseObj(userResp);
        String openId = firstNonBlank(
                userJson.getStr(SocialConstants.Field.OPEN_ID),
                userJson.getStr(SocialConstants.Field.OPENID),
                userJson.getStr(SocialConstants.Field.UNION_ID));
        if (StrUtil.isBlank(openId)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "钉钉用户信息缺 openId: " + userResp);
        }
        return new SocialProfile(
                platform(),
                openId,
                userJson.getStr(SocialConstants.Field.UNION_ID),
                firstNonBlank(
                        userJson.getStr(DingTalkSocialConstants.User.NICK),
                        userJson.getStr(SocialConstants.Field.NAME)),
                userJson.getStr(DingTalkSocialConstants.User.AVATAR_URL),
                null);
    }
}
