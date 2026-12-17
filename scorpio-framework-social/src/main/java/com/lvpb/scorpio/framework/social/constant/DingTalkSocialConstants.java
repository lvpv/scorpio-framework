package com.lvpb.scorpio.framework.social.constant;

/**
 * 钉钉开放平台社交对接常量。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public final class DingTalkSocialConstants {

    /** 默认授权页 */
    public static final String DEFAULT_AUTHORIZE_URL = "https://login.dingtalk.com/oauth2/auth";

    /** 默认换 token */
    public static final String DEFAULT_TOKEN_URL = "https://api.dingtalk.com/v1.0/oauth2/userAccessToken";

    /** 默认用户信息 */
    public static final String DEFAULT_USERINFO_URL = "https://api.dingtalk.com/v1.0/contact/users/me";

    /** 授权 scope */
    public static final String SCOPE_OPENID = "openid";

    /** 授权 prompt */
    public static final String PROMPT_CONSENT = "consent";

    /** 用户信息请求头 */
    public static final String HEADER_ACCESS_TOKEN = "x-acs-dingtalk-access-token";

    private DingTalkSocialConstants() {
    }

    /** 授权 URL 查询参数（钉钉侧命名）。 */
    public static final class Query {

        /** 固定取值 {@code prompt}。 */
        public static final String PROMPT = "prompt";

        private Query() {
        }
    }

    /** 换 token JSON 请求体字段（驼峰）。 */
    public static final class TokenBody {

        /** 固定取值 {@code clientId}。 */
        public static final String CLIENT_ID = "clientId";
        /** 固定取值 {@code clientSecret}。 */
        public static final String CLIENT_SECRET = "clientSecret";
        /** 固定取值 {@code code}。 */
        public static final String CODE = "code";
        /** 固定取值 {@code grantType}。 */
        public static final String GRANT_TYPE = "grantType";

        private TokenBody() {
        }
    }

    /** 用户信息响应字段。 */
    public static final class User {

        /** 固定取值 {@code nick}。 */
        public static final String NICK = "nick";
        /** 固定取值 {@code avatarUrl}。 */
        public static final String AVATAR_URL = "avatarUrl";

        private User() {
        }
    }
}
