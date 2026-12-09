package com.lvpb.scorpio.framework.social.spi;

import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.model.SocialPlatformConfig;
import com.lvpb.scorpio.framework.social.model.SocialProfile;
import org.jspecify.annotations.NonNull;

/**
 * 外部 IdP 连接器（授权 URL + 授权码换档案）。
 *
 * @author lvpb
 * @since 2026-12-10
 */
public interface SocialClient {

    /**
     * 平台枚举（系统支持的有限集合）。
     *
     * @return 平台
     */
    @NonNull
    SocialPlatform platform();

    /**
     * 构造第三方授权跳转 URL。
     *
     * @param config 平台配置
     * @param state  CSRF state
     * @return 完整 authorize URL
     */
    @NonNull
    String buildAuthorizeUrl(@NonNull SocialPlatformConfig config, @NonNull String state);

    /**
     * 用授权码换取社交档案。
     *
     * @param config 平台配置
     * @param code   授权码
     * @return 档案
     */
    @NonNull
    SocialProfile exchangeCode(@NonNull SocialPlatformConfig config, @NonNull String code);
}
