package com.lvpb.scorpio.framework.auth.facade;

import org.jspecify.annotations.Nullable;
import com.lvpb.scorpio.framework.auth.enums.ClientType;
import com.lvpb.scorpio.framework.auth.constant.AuthConstants;

/**
 * 登录命令（17 号规格 Q-A04③——全量形态，简化重载由门面提供）
 *
 * @param grantType    登录方式（password/sms_code/social/qr_code）
 * @param username     登录名（password 方式）
 * @param password     密码明文（password 方式）
 * @param phone        手机号（sms_code 方式）
 * @param code         验证码（sms_code 方式）
 * @param platform     社交平台（social 方式）
 * @param socialUserId 社交用户 openId（social 方式）
 * @param tenantId     租户 ID（可空——null 平台租户兑底）
 * @param device       设备类型（可空——默认 ADMIN_WEB）
 * @param ip           来源 IP（审计）
 * @param userAgent    请求 UA（审计）
 * @param qrCodeId     扫码票据（qr_code 方式——2026-11-01 新增，兼容构造置 null）
 */
public record LoginCommand(
        String grantType,
        @Nullable String username,
        @Nullable String password,
        @Nullable String phone,
        @Nullable String code,
        @Nullable String platform,
        @Nullable String socialUserId,
        @Nullable Long tenantId,
        @Nullable ClientType device,
        @Nullable String ip,
        @Nullable String userAgent,
        @Nullable String qrCodeId) {

    /**
     * 兼容构造（11 参旧签名——2026-11-01 新增 qrCodeId 字段的零侵入扩展：
     * 全部既有调用点零改动；qr_code 方式用 canonical 12 参或 {@link #qrCode} 工厂）。
     *
     * @param grantType    登录方式
     * @param username     登录名
     * @param password     密码
     * @param phone        手机号
     * @param code         验证码
     * @param platform     社交平台
     * @param socialUserId 社交 openId
     * @param tenantId     租户
     * @param device       设备
     * @param ip           来源 IP
     * @param userAgent    请求 UA
     */
    public LoginCommand(String grantType, @Nullable String username, @Nullable String password,
                        @Nullable String phone, @Nullable String code, @Nullable String platform,
                        @Nullable String socialUserId, @Nullable Long tenantId,
                        @Nullable ClientType device, @Nullable String ip, @Nullable String userAgent) {
        this(grantType, username, password, phone, code, platform, socialUserId,
                tenantId, device, ip, userAgent, null);
    }

    /**
     * 密码登录简化工厂。
     */
    public static LoginCommand password(String username, String password) {
        return new LoginCommand(AuthConstants.GRANT_TYPE_PASSWORD, username, password, null, null, null, null,
                null, null, null, null);
    }

    /**
     * 密码登录 + 租户 + 设备。
     */
    public static LoginCommand password(String username, String password,
                                         Long tenantId, ClientType device, String ip, String userAgent) {
        return new LoginCommand(AuthConstants.GRANT_TYPE_PASSWORD, username, password, null, null, null, null,
                tenantId, device, ip, userAgent);
    }

    /**
     * 社交登录简化工厂。
     */
    public static LoginCommand social(String platform, String socialUserId) {
        return new LoginCommand(AuthConstants.GRANT_TYPE_SOCIAL, null, null, null, null, platform, socialUserId,
                null, null, null, null);
    }

    /**
     * 扫码登录简化工厂（2026-11-01 新增——qrCodeId 由 QrCodeStore.create 生成；
     * 策略侧消费 CONFIRMED 态票据并一次性作废）。
     *
     * @param qrCodeId 扫码票据
     * @param device   设备类型（Web 端会话）
     * @param ip       来源 IP（审计）
     * @return 登录命令
     */
    public static LoginCommand qrCode(String qrCodeId, @Nullable ClientType device, @Nullable String ip) {
        return new LoginCommand(AuthConstants.GRANT_TYPE_QR_CODE, null, null, null, null, null, null,
                null, device, ip, null, qrCodeId);
    }
}
