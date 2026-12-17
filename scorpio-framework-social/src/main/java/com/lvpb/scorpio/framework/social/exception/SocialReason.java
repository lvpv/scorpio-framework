package com.lvpb.scorpio.framework.social.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * social 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public enum SocialReason implements FrameworkReason {

    /** 业务未实现 SocialAccountStore */
    SOCIAL_ACCOUNT_STORE_REQUIRED(
            "SocialAccountStore 未注册——启用 scorpio.social 须由业务实现绑定存储"),

    /** 业务未提供任何平台配置源可读配置 */
    SOCIAL_PLATFORM_CONFIG_REQUIRED(
            "社交平台配置缺失——实现 SocialPlatformConfigSource 或在 scorpio.social.platforms.* 配置"),

    /** 请求的平台无连接器 */
    SOCIAL_CLIENT_NOT_FOUND("未注册的社交平台连接器"),

    /** 同平台注册了多个 SocialClient */
    SOCIAL_CLIENT_DUPLICATE("同一 platform 只能注册一个 SocialClient");

    private final String message;

    SocialReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块编号，用于拼异常码。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "social";
    }

    /**
     * 返回原因短语。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 返回给调用方看的说明。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String message() {
        return message;
    }
}
