package com.lvpb.scorpio.framework.social.client;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.social.constant.GiteeSocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.model.SocialPlatformConfig;
import com.lvpb.scorpio.framework.social.model.SocialProfile;
import org.jspecify.annotations.NonNull;

/**
 * 码云 Gitee OAuth（授权码 → access_token → /api/v5/user）。
 *
 * @author lvpb
 * @since 2026-12-10
 * @see <a href="https://gitee.com/api/v5/oauth_doc">Gitee OAuth 文档</a>
 */
public class GiteeSocialClient extends AbstractSocialClient {

    @Override
    public @NonNull SocialPlatform platform() {
        return SocialPlatform.GITEE;
    }

    @Override
    public @NonNull String buildAuthorizeUrl(@NonNull SocialPlatformConfig config, @NonNull String state) {
        return buildOAuthAuthorizeUrl(config, GiteeSocialConstants.DEFAULT_AUTHORIZE_URL, state, null);
    }

    @Override
    public @NonNull SocialProfile exchangeCode(@NonNull SocialPlatformConfig config, @NonNull String code) {
        requireConfig(config);
        if (StrUtil.isBlank(code)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "缺少授权码");
        }
        String tokenUrl = urlOrDefault(config.tokenUrl(), GiteeSocialConstants.DEFAULT_TOKEN_URL);
        String userInfoUrl = urlOrDefault(config.userInfoUrl(), GiteeSocialConstants.DEFAULT_USERINFO_URL);

        String tokenResp;
        try (HttpResponse tokenHttp = HttpRequest.post(tokenUrl)
                .form(SocialConstants.Param.GRANT_TYPE, SocialConstants.Param.GRANT_TYPE_AUTHORIZATION_CODE)
                .form(SocialConstants.Param.CODE, code.trim())
                .form(SocialConstants.Param.CLIENT_ID, config.clientId())
                .form(SocialConstants.Param.CLIENT_SECRET, config.clientSecret())
                .form(SocialConstants.Param.REDIRECT_URI, config.redirectUri())
                .timeout(httpTimeoutMs(config))
                .execute()) {
            tokenResp = tokenHttp.body();
        }
        JSONObject tokenJson = JSONUtil.parseObj(tokenResp);
        String accessToken = tokenJson.getStr(SocialConstants.Field.ACCESS_TOKEN);
        if (StrUtil.isBlank(accessToken)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "码云换 token 失败: " + tokenResp);
        }

        String userResp;
        try (HttpResponse userHttp = HttpRequest.get(userInfoUrl)
                .form(SocialConstants.Param.ACCESS_TOKEN, accessToken)
                .timeout(httpTimeoutMs(config))
                .execute()) {
            userResp = userHttp.body();
        }
        JSONObject userJson = JSONUtil.parseObj(userResp);
        String openId = firstNonBlank(
                stringOf(userJson.get(SocialConstants.Field.ID)),
                userJson.getStr(SocialConstants.Field.LOGIN));
        if (StrUtil.isBlank(openId)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "码云用户信息缺 id: " + userResp);
        }
        return new SocialProfile(
                platform(),
                openId,
                null,
                firstNonBlank(
                        userJson.getStr(SocialConstants.Field.NAME),
                        userJson.getStr(SocialConstants.Field.LOGIN)),
                userJson.getStr(GiteeSocialConstants.User.AVATAR_URL),
                null);
    }

    @NonNull
    private static String stringOf(Object value) {
        return ObjectUtil.isNull(value) ? "" : String.valueOf(value);
    }
}
