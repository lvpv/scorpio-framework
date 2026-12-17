package com.lvpb.scorpio.framework.social.constant;

/**
 * 社交模块常量（配置前缀、共享 OAuth 参数名、HTTP 约定）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public final class SocialConstants {

    /** 配置前缀 */
    public static final String CONFIG_PREFIX = "scorpio.social";

    /** state 缓存键前缀 */
    public static final String STATE_KEY_PREFIX = "scorpio:social:state:";

    /** state 默认有效秒数 */
    public static final long STATE_TTL_SECONDS = 300L;

    /** HTTP 超时（毫秒） */
    public static final int HTTP_TIMEOUT_MS = 15_000;

    private SocialConstants() {
    }

    /** URL 查询串符号。 */
    public static final class Symbol {

        /** {@code ?} */
        public static final char QUESTION = '?';

        /** {@code &} */
        public static final char AMP = '&';

        /** {@code =} */
        public static final char EQUALS = '=';

        private Symbol() {
        }
    }

    /** 授权 URL / 表单常用参数名（跨平台可复用）。 */
    public static final class Param {

        /** 固定取值 {@code client_id}。 */
        public static final String CLIENT_ID = "client_id";
        /** 固定取值 {@code client_secret}。 */
        public static final String CLIENT_SECRET = "client_secret";
        /** 固定取值 {@code redirect_uri}。 */
        public static final String REDIRECT_URI = "redirect_uri";
        /** 固定取值 {@code response_type}。 */
        public static final String RESPONSE_TYPE = "response_type";
        /** 固定取值 {@code code}。 */
        public static final String RESPONSE_TYPE_CODE = "code";
        /** 固定取值 {@code scope}。 */
        public static final String SCOPE = "scope";
        /** 固定取值 {@code state}。 */
        public static final String STATE = "state";
        /** 固定取值 {@code code}。 */
        public static final String CODE = "code";
        /** 固定取值 {@code grant_type}。 */
        public static final String GRANT_TYPE = "grant_type";
        /** 固定取值 {@code authorization_code}。 */
        public static final String GRANT_TYPE_AUTHORIZATION_CODE = "authorization_code";
        /** 固定取值 {@code access_token}。 */
        public static final String ACCESS_TOKEN = "access_token";

        private Param() {
        }
    }

    /** 请求头。 */
    public static final class Header {

        /** 固定取值 {@code Content-Type}。 */
        public static final String CONTENT_TYPE = "Content-Type";
        /** 固定取值 {@code application/json}。 */
        public static final String APPLICATION_JSON = "application/json";
        /** 固定取值 {@code application/x-www-form-urlencoded}。 */
        public static final String APPLICATION_FORM = "application/x-www-form-urlencoded";

        private Header() {
        }
    }

    /**
     * 字段名。
     *
     * <p>含两类：外部 IdP 响应别名（多为 snake / 小写）；本系统第一方 JSON（camelCase）。
     */
    public static final class Field {

        // —— 外部 IdP 响应常见别名 ——
        /** 固定取值 {@code access_token}。 */
        public static final String ACCESS_TOKEN = "access_token";
        /** 固定取值 {@code accessToken}。 */
        public static final String ACCESS_TOKEN_CAMEL = "accessToken";
        /** 固定取值 {@code openid}。 */
        public static final String OPENID = "openid";
        /** 固定取值 {@code name}。 */
        public static final String NAME = "name";
        /** 固定取值 {@code login}。 */
        public static final String LOGIN = "login";
        /** 固定取值 {@code id}。 */
        public static final String ID = "id";

        // —— 本系统第一方 JSON（API / 绑定体 / 回调视图）——
        /** 固定取值 {@code platform}。 */
        public static final String PLATFORM = "platform";
        /** 固定取值 {@code openId}。 */
        public static final String OPEN_ID = "openId";
        /** 固定取值 {@code unionId}。 */
        public static final String UNION_ID = "unionId";
        /** 固定取值 {@code nickname}。 */
        public static final String NICKNAME = "nickname";
        /** 固定取值 {@code avatar}。 */
        public static final String AVATAR = "avatar";
        /** 固定取值 {@code bound}。 */
        public static final String BOUND = "bound";
        /** 固定取值 {@code userId}。 */
        public static final String USER_ID = "userId";
        /** 固定取值 {@code state}。 */
        public static final String STATE = "state";
        /** 固定取值 {@code authorizeUrl}。 */
        public static final String AUTHORIZE_URL = "authorizeUrl";

        private Field() {
        }
    }
}
