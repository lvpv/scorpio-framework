package com.lvpb.scorpio.framework.oauth.constant;

/**
 * 路径、官方参数名、第一方字段名。
 *
 * @author lvpb
 * @since 2026-12-07
 */
public final class OauthConstants {

    public static final String BEARER = "Bearer";

    private OauthConstants() {
    }

    /** 开放协议路径。 */
    public static final class Path {

        public static final String AUTHORIZE = "/oauth2/authorize";
        public static final String DO_LOGIN = "/oauth2/doLogin";
        public static final String DO_CONFIRM = "/oauth2/doConfirm";
        public static final String TOKEN = "/oauth2/token";
        public static final String REFRESH = "/oauth2/refresh";
        public static final String REVOKE = "/oauth2/revoke";
        public static final String CLIENT_TOKEN = "/oauth2/client_token";
        public static final String GET_REDIRECT_URI = "/oauth2/getRedirectUri";
        public static final String USERINFO = "/oauth2/userinfo";
        public static final String INTROSPECT = "/oauth2/introspect";
        public static final String JWKS = "/oauth2/jwks";
        public static final String DISCOVERY = "/.well-known/openid-configuration";
        /** RFC 8628 Device Authorization */
        public static final String DEVICE_AUTHORIZATION = "/oauth2/device_authorization";
        /** 用户确认页/API（verification_uri） */
        public static final String DEVICE = "/oauth2/device";
        public static final String DEVICE_CONFIRM = "/oauth2/device/confirm";

        private Path() {
        }
    }

    /** 官方表单 / URL 参数。 */
    public static final class Param {

        public static final String GRANT_TYPE = "grant_type";
        public static final String CLIENT_ID = "client_id";
        public static final String CLIENT_SECRET = "client_secret";
        public static final String USERNAME = "username";
        public static final String PASSWORD = "password";
        public static final String CODE = "code";
        public static final String SCOPE = "scope";
        public static final String REDIRECT_URI = "redirect_uri";
        public static final String REFRESH_TOKEN = "refresh_token";
        public static final String RESPONSE_TYPE = "response_type";
        public static final String ACCESS_TOKEN = "access_token";
        public static final String STATE = "state";
        public static final String PHONE = "phone";
        public static final String PLATFORM = "platform";
        public static final String SOCIAL_USER_ID = "social_user_id";
        public static final String QR_CODE_ID = "qr_code_id";
        /** 非标准扩展：记住我；仅字面量 {@code true}（见 {@link Boolean#parseBoolean}） */
        public static final String REMEMBER_ME = "remember_me";
        public static final String CODE_CHALLENGE = "code_challenge";
        public static final String CODE_CHALLENGE_METHOD = "code_challenge_method";
        public static final String CODE_VERIFIER = "code_verifier";
        public static final String TOKEN = "token";
        public static final String NONCE = "nonce";
        public static final String CLIENT_ASSERTION = "client_assertion";
        public static final String CLIENT_ASSERTION_TYPE = "client_assertion_type";
        public static final String DEVICE_CODE = "device_code";
        public static final String USER_CODE = "user_code";
        public static final String APPROVE = "approve";

        private Param() {
        }
    }

    /**
     * 第一方 JSON 字段 / 会话标记。
     *
     * <p>写入 AT/RT {@code extraData} 时类型约定见
     * {@link com.lvpb.scorpio.framework.oauth.session.OauthTokenExtra}。</p>
     */
    public static final class Field {

        public static final String GRANT_TYPE = "grantType";
        public static final String CLIENT_ID = "clientId";
        public static final String USERNAME = "username";
        public static final String PASSWORD = "password";
        public static final String PHONE = "phone";
        public static final String CODE = "code";
        public static final String PLATFORM = "platform";
        public static final String SOCIAL_USER_ID = "socialUserId";
        public static final String QR_CODE_ID = "qrCodeId";
        public static final String REDIRECT_URI = "redirectUri";
        public static final String REFRESH_TOKEN = "refreshToken";
        public static final String AUTHORIZATION_CODE = "authorizationCode";
        /** 社交回调附带的换票提示对象 */
        public static final String GRANT_HINT = "grantHint";
        /** Boolean */
        public static final String REMEMBER_ME = "rememberMe";
        /** Long */
        public static final String TENANT_ID = "tenantId";
        /** Long */
        public static final String USER_ID = "userId";
        /** String：登录 IP */
        public static final String LOGIN_IP = "loginIp";
        /** Long：登录时间 epoch millis */
        public static final String LOGIN_TIME = "loginTime";

        private Field() {
        }
    }

    public static final class View {

        public static final String NEED_LOGIN = "need login";
        public static final String NEED_CONFIRM = "need confirm";
        public static final String MISSING_PARAM = "缺少参数: ";
        public static final String NO_USER = "客户端凭证没有用户信息";

        private View() {
        }
    }

    public static final class Claim {

        public static final String USERNAME = "username";
        public static final String NAME = "name";
        public static final String EMAIL = "email";
        public static final String PHONE_NUMBER = "phone_number";
        public static final String PICTURE = "picture";
        public static final String LOGIN_ID = "loginId";

        private Claim() {
        }
    }

    public static final class Scope {

        public static final String PROFILE = "profile";

        private Scope() {
        }
    }
}
