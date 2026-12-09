package com.lvpb.scorpio.framework.social.config;

import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import java.util.EnumMap;
import java.util.Map;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 社交模块开关与可选 yml 平台配置。
 *
 * @author lvpb
 * @since 2026-12-10
 */
@Data
@ConfigurationProperties(SocialConstants.CONFIG_PREFIX)
public class ScorpioSocialProperties {

    /** 总开关；true 才装配 */
    private boolean enabled = false;

    /**
     * 调用外部 IdP 的 HTTP 超时（毫秒）；默认 {@link SocialConstants#HTTP_TIMEOUT_MS}。
     */
    private int httpTimeoutMs = SocialConstants.HTTP_TIMEOUT_MS;

    /**
     * 平台配置（键为 {@link SocialPlatform}；yml 写枚举名，如 {@code DINGTALK}）。
     *
     * <p>也可由业务 {@code SocialPlatformConfigSource} 提供；两边都有时业务 SPI 优先，不合并字段。</p>
     */
    private Map<SocialPlatform, Platform> platforms = new EnumMap<>(SocialPlatform.class);

    /**
     * 单个平台 yml 项。
     */
    @Data
    public static class Platform {

        /** 应用 ID */
        private String clientId;

        /** 应用密钥 */
        private String clientSecret;

        /** 回调地址 */
        private String redirectUri;

        /** 授权 URL 覆盖 */
        private String authorizeUrl;

        /** token URL 覆盖 */
        private String tokenUrl;

        /** 用户信息 URL 覆盖 */
        private String userInfoUrl;

        /** 本平台 HTTP 超时覆盖（毫秒）；空则用全局 {@link #httpTimeoutMs} */
        private Integer httpTimeoutMs;
    }
}
