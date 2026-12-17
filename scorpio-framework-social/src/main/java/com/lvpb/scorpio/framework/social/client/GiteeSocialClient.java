package com.lvpb.scorpio.framework.social.client;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.social.constant.GiteeSocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.model.SocialPlatformConfig;
import com.lvpb.scorpio.framework.social.model.SocialProfile;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.NonNull;
import org.springframework.util.StringUtils;

/**
 * 码云 Gitee OAuth（授权码 → access_token → /api/v5/user）。
 *
 * @author lvpb
 * @since 2026-12-10
 * @see <a href="https://gitee.com/api/v5/oauth_doc">Gitee OAuth 文档</a>
 */
public class GiteeSocialClient extends AbstractSocialClient {

    /**
     * 返回社交平台。
     *
     * {@inheritDoc}
     *
     * @return 结果
     */
    @Override
    public @NonNull SocialPlatform platform() {
        return SocialPlatform.GITEE;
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
        return buildOAuthAuthorizeUrl(config, GiteeSocialConstants.DEFAULT_AUTHORIZE_URL, state, null);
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
        String tokenUrl = urlOrDefault(config.tokenUrl(), GiteeSocialConstants.DEFAULT_TOKEN_URL);
        String userInfoUrl = urlOrDefault(config.userInfoUrl(), GiteeSocialConstants.DEFAULT_USERINFO_URL);

        Map<String, String> form = new LinkedHashMap<>();
        form.put(SocialConstants.Param.GRANT_TYPE, SocialConstants.Param.GRANT_TYPE_AUTHORIZATION_CODE);
        form.put(SocialConstants.Param.CODE, code.trim());
        form.put(SocialConstants.Param.CLIENT_ID, config.clientId());
        form.put(SocialConstants.Param.CLIENT_SECRET, config.clientSecret());
        form.put(SocialConstants.Param.REDIRECT_URI, config.redirectUri());
        String tokenResp = SocialHttp.postForm(tokenUrl, form, httpTimeoutMs(config));
        Map<String, Object> tokenJson = SocialHttp.parseObject(tokenResp);
        String accessToken = SocialHttp.str(tokenJson, SocialConstants.Field.ACCESS_TOKEN);
        if (!StringUtils.hasText(accessToken)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "码云换 token 失败: " + tokenResp);
        }

        Map<String, String> query = Map.of(SocialConstants.Param.ACCESS_TOKEN, accessToken);
        String userResp = SocialHttp.get(userInfoUrl, null, query, httpTimeoutMs(config));
        Map<String, Object> userJson = SocialHttp.parseObject(userResp);
        String openId = firstNonBlank(
                SocialHttp.str(userJson, SocialConstants.Field.ID),
                SocialHttp.str(userJson, SocialConstants.Field.LOGIN));
        if (!StringUtils.hasText(openId)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM, "码云用户信息缺 id: " + userResp);
        }
        return new SocialProfile(
                platform(),
                openId,
                null,
                firstNonBlank(
                        SocialHttp.str(userJson, SocialConstants.Field.NAME),
                        SocialHttp.str(userJson, SocialConstants.Field.LOGIN)),
                SocialHttp.str(userJson, GiteeSocialConstants.User.AVATAR_URL),
                null);
    }
}
