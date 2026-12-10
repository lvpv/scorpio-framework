package com.lvpb.scorpio.framework.oauth.constant;

/**
 * grant_type 名：标准 + 自定义（均走 {@code /oauth2/token}）。
 *
 * @author lvpb
 * @since 2026-12-05
 */
public final class OauthGrantTypes {

    public static final String AUTHORIZATION_CODE = "authorization_code";
    public static final String IMPLICIT = "implicit";
    public static final String PASSWORD = "password";
    public static final String CLIENT_CREDENTIALS = "client_credentials";
    public static final String REFRESH_TOKEN = "refresh_token";
    /** 自定义：短信 */
    public static final String SMS_CODE = "sms_code";
    /** 自定义：扫码 */
    public static final String QR_CODE = "qr_code";
    /** 自定义：社交 */
    public static final String SOCIAL = "social";
    /** RFC 8628 Device Code（URN） */
    public static final String DEVICE_CODE = "urn:ietf:params:oauth:grant-type:device_code";
    /** Device Code 短名兼容 */
    public static final String DEVICE_CODE_SHORT = "device_code";

    private OauthGrantTypes() {
    }
}
