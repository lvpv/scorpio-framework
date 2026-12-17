package com.lvpb.scorpio.framework.social.config;

import com.lvpb.scorpio.framework.social.config.ScorpioSocialProperties.Platform;
import com.lvpb.scorpio.framework.social.constant.SocialConstants;
import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.model.SocialPlatformConfig;
import com.lvpb.scorpio.framework.social.spi.SocialPlatformConfigSource;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;
import org.springframework.util.StringUtils;

/**
 * 从 {@link ScorpioSocialProperties#getPlatforms()} 读取配置。
 *
 * <p>优先级最低（{@link Ordered#LOWEST_PRECEDENCE}），业务 {@link SocialPlatformConfigSource} 可覆盖。</p>
 *
 * @author lvpb
 * @since 2026-12-10
 */
public class PropertiesSocialPlatformConfigSource implements SocialPlatformConfigSource {

    private final @NonNull ScorpioSocialProperties properties;

    /**
     * @param properties 模块配置
     */
    public PropertiesSocialPlatformConfigSource(@NonNull ScorpioSocialProperties properties) {
        this.properties = properties;
    }

    /**
     * 返回顺序。数值越小越先执行。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param platform 平台
     * @return 结果
     */
    @Override
    public @Nullable SocialPlatformConfig getConfig(@NonNull SocialPlatform platform) {
        Map<SocialPlatform, Platform> map = properties.getPlatforms();
        if (Objects.isNull(map) || map.isEmpty()) {
            return null;
        }
        Platform row = map.get(platform);
        if (Objects.isNull(row)
                || isBlank(row.getClientId())
                || isBlank(row.getClientSecret())
                || isBlank(row.getRedirectUri())) {
            return null;
        }
        return new SocialPlatformConfig(
                platform,
                row.getClientId().trim(),
                row.getClientSecret().trim(),
                row.getRedirectUri().trim(),
                trimToNull(row.getAuthorizeUrl()),
                trimToNull(row.getTokenUrl()),
                trimToNull(row.getUserInfoUrl()),
                resolveHttpTimeoutMs(row));
    }

    /**
     * 平台覆盖 &gt; 全局 {@code http-timeout-ms} &gt; 默认常量。
     */
    private int resolveHttpTimeoutMs(@NonNull Platform row) {
        Integer platformTimeout = row.getHttpTimeoutMs();
        if (Objects.nonNull(platformTimeout) && platformTimeout > 0) {
            return platformTimeout;
        }
        int global = properties.getHttpTimeoutMs();
        return global > 0 ? global : SocialConstants.HTTP_TIMEOUT_MS;
    }

    private static boolean isBlank(@Nullable String value) {
        return !StringUtils.hasText(value);
    }

    @Nullable
    private static String trimToNull(@Nullable String value) {
        if (Objects.isNull(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
