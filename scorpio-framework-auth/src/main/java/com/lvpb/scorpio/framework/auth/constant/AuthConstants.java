package com.lvpb.scorpio.framework.auth.constant;

/**
 * auth 模块契约常量（2026-11-01 字面量治理回填——用户裁决）
 *
 * <p><b>治理动因：</b>grantType 字面量（"password"/"sms_code"/"social"）在
 * auth 三策略 / LoginCommand 工厂 / oauth 三 GrantHandler / example 间重复
 * 12+ 处；SMS 验证码 key 前缀（"sms:"）更是<b>框架策略与业务发码的跨模块
 * 约定</b>——各写一遍改一处炸一处。本类即单一事实源。</p>
 *
 * <p><b>grantType 为什么是常量而非枚举：</b>策略注册表是扩展点
 * （业务注册 LoginStrategy Bean 即自定义登录方式），枚举会封死扩展——
 * String + 常量约定（与 MP 的 DbType 等开放枚举哲学一致）。</p>
 *
 * @author lvpb
 */
public final class AuthConstants {

    private AuthConstants() {
    }

    /**
     * 密码登录方式标识
     */
    public static final String GRANT_TYPE_PASSWORD = "password";

    /**
     * 短信验证码登录方式标识
     */
    public static final String GRANT_TYPE_SMS_CODE = "sms_code";

    /**
     * 社交登录方式标识
     */
    public static final String GRANT_TYPE_SOCIAL = "social";

    /**
     * 扫码登录方式标识（2026-11-01 用户新增——策略注册表加一种方式，
     * NATIVE 会话登录与 oauth grant 两端同时生效）
     */
    public static final String GRANT_TYPE_QR_CODE = "qr_code";

    /**
     * 凭证式标识（RFC 6749 client_credentials——oauth 模块 GrantHandler 消费，
     * 2026-11-01 实测补全：官方无内置 handler）
     */
    public static final String GRANT_TYPE_CLIENT_CREDENTIALS = "client_credentials";

    /**
     * 短信验证码缓存 key 前缀（业务发码与 LoginStrategy 共用：{@code sms:{phone}}）
     */
    public static final String SMS_CODE_CACHE_PREFIX = "sms:";

    /**
     * 扫码票据缓存 key 前缀（业务票据与 LoginStrategy 共用：{@code qr:{qrCodeId}}）
     */
    public static final String QR_CODE_CACHE_PREFIX = "qr:";

}
