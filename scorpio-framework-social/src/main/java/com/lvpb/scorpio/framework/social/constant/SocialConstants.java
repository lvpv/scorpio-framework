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

        public static final String CLIENT_ID = "client_id";
        public static final String CLIENT_SECRET = "client_secret";
        public static final String REDIRECT_URI = "redirect_uri";
        public static final String RESPONSE_TYPE = "response_type";
        public static final String RESPONSE_TYPE_CODE = "code";
        public static final String SCOPE = "scope";
        public static final String STATE = "state";
        public static final String CODE = "code";
        public static final String GRANT_TYPE = "grant_type";
        public static final String GRANT_TYPE_AUTHORIZATION_CODE = "authorization_code";
        public static final String ACCESS_TOKEN = "access_token";

        private Param() {
        }
    }

    /** 请求头。 */
    public static final class Header {

        public static final String CONTENT_TYPE = "Content-Type";
        public static final String APPLICATION_JSON = "application/json";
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
        public static final String ACCESS_TOKEN = "access_token";
        public static final String ACCESS_TOKEN_CAMEL = "accessToken";
        public static final String OPENID = "openid";
        public static final String NAME = "name";
        public static final String LOGIN = "login";
        public static final String ID = "id";

        // —— 本系统第一方 JSON（API / 绑定体 / 回调视图）——
        public static final String PLATFORM = "platform";
        public static final String OPEN_ID = "openId";
        public static final String UNION_ID = "unionId";
        public static final String NICKNAME = "nickname";
        public static final String AVATAR = "avatar";
        public static final String BOUND = "bound";
        public static final String USER_ID = "userId";
        public static final String STATE = "state";
        public static final String AUTHORIZE_URL = "authorizeUrl";

        private Field() {
        }
    }
}
