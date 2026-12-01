package com.lvpb.scorpio.framework.auth.social;

import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 社交登录通用模板（17 号规格 Q-A12——OAuth2 授权码客户端流程）
 *
 * <p>机制层写一次，各平台经 Profile 驱动复用：三步（authorize 跳转 URL 构造 /
 * token 换取 / 用户信息拉取+归一化）。所有差异在 Profile 层——机制零分支。</p>
 *
 * <p><b>零端点纪律</b>：本类不注册任何 HTTP 端点——跳转/回调端点由业务/平台层
 * 封装（回调收到 code 后调 exchangeToken + fetchUser）。</p>
 *
 * @author lvpb
 */
public class SocialLoginTemplate {

    /**
     * 构造授权跳转 URL（浏览器跳转 IdP 登录页）。
     *
     * @param profile   平台配置
     * @param redirectUri 回调地址
     * @param state     防 CSRF 随机串（调用方生成并暂存）
     * @return 授权 URL
     */
    public String buildAuthorizeUrl(@NonNull IdpProfile profile, @NonNull String redirectUri,
                                     @NonNull String state) {
        StringBuilder url = new StringBuilder(profile.authorizeUrl());
        url.append(url.indexOf("?") > 0 ? "&" : "?");
        url.append("client_id=").append(profile.clientId());
        url.append("&redirect_uri=").append(java.net.URLEncoder.encode(redirectUri, java.nio.charset.StandardCharsets.UTF_8));
        url.append("&response_type=code");
        String scopeName = ObjectUtil.defaultIfNull(profile.scopeParam(), "scope");
        url.append("&").append(scopeName).append("=openid");
        url.append("&state=").append(state);
        return url.toString();
    }

    /**
     * 换取 access-token（POST tokenUrl——code 换 token）。
     *
     * @param profile   平台配置
     * @param code      授权码（回调收到的）
     * @param redirectUri 回调地址
     * @return IdP 的 access-token（原始 JSON——各平台 token 响应结构不同由 Profile 层处理）
     */
    public JSONObject exchangeToken(@NonNull IdpProfile profile, @NonNull String code,
                                     @NonNull String redirectUri) {
        java.util.Map<String, Object> params = new java.util.HashMap<>();
        params.put("client_id", profile.clientId());
        params.put("client_secret", profile.clientSecret());
        params.put("code", code);
        params.put("redirect_uri", redirectUri);
        params.put("grant_type", "authorization_code");
        if (ObjectUtil.isNotNull(profile.extraTokenParams())) {
            params.putAll(profile.extraTokenParams());
        }
        String response = HttpUtil.post(profile.tokenUrl(), params);
        return JSONUtil.parseObj(response);
    }

    /**
     * 拉取用户信息并归一化（fetchUser——平台差异在 fieldMapping 终结）。
     *
     * @param profile   平台配置
     * @param tokenResponse exchangeToken 返回的原始 JSON
     * @return 归一化 SocialUser
     */
    public SocialUser fetchUser(@NonNull IdpProfile profile, @NonNull JSONObject tokenResponse) {
        String accessToken = tokenResponse.getStr("access_token");
        if (StrUtil.isBlank(accessToken)) {
            throw new IllegalArgumentException("IdP token 响应缺 access_token: " + tokenResponse);
        }
        String response = HttpUtil.get(profile.userInfoUrl() + "?access_token=" + accessToken);
        JSONObject userInfo = JSONUtil.parseObj(response);
        String openId = extractField(userInfo, profile.openIdField());
        if (StrUtil.isBlank(openId)) {
            openId = tokenResponse.getStr("openid");
        }
        if (StrUtil.isBlank(openId)) {
            throw new IllegalArgumentException("IdP 用户信息缺 openId（fieldMapping 可能配置错误）");
        }
        String unionId = StrUtil.isBlank(profile.unionIdField()) ? null : extractField(userInfo, profile.unionIdField());
        String nickname = StrUtil.isBlank(profile.nicknameField()) ? null : extractField(userInfo, profile.nicknameField());
        String avatar = StrUtil.isBlank(profile.avatarField()) ? null : extractField(userInfo, profile.avatarField());
        return new SocialUser(profile.platform(), openId, unionId, nickname, avatar);
    }

    /**
     * 从 JSON 提取字段（支持点号路径——"user_info.openid" 两层取值）。
     *
     * @param json     响应 JSON
     * @param fieldPath 字段路径
     * @return 值；不存在返回 null
     */
    @Nullable
    private String extractField(JSONObject json, String fieldPath) {
        if (StrUtil.isBlank(fieldPath)) {
            return null;
        }
        String[] parts = fieldPath.split("\\.");
        Object current = json;
        for (String part : parts) {
            if (current instanceof JSONObject obj) {
                current = obj.get(part);
            } else {
                return null;
            }
        }
        return ObjectUtil.isNotNull(current) ? String.valueOf(current) : null;
    }
}
