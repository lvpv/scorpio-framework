package com.lvpb.scorpio.framework.social.spi;

import com.lvpb.scorpio.framework.social.constant.SocialPlatform;
import com.lvpb.scorpio.framework.social.model.SocialPlatformConfig;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.core.Ordered;

/**
 * 社交平台配置源（业务库表 / 配置中心 / yml 默认源）。
 *
 * <p>多源并存时：按 {@link #getOrder()} 升序（数值越小越优先），
 * <strong>先命中完整配置先用、不合并</strong>。业务 SPI 默认 {@code 0}；
 * yml 源为 {@link Ordered#LOWEST_PRECEDENCE}（最低）。</p>
 *
 * @author lvpb
 * @since 2026-12-10
 */
public interface SocialPlatformConfigSource extends Ordered {

    /**
     * 业务源默认优先级；小于 yml 内置源。
     *
     * @return {@code 0}
     */
    @Override
    default int getOrder() {
        return 0;
    }

    /**
     * 按平台读取配置。
     *
     * @param platform 平台
     * @return 配置；不存在返回 {@code null}
     */
    @Nullable
    SocialPlatformConfig getConfig(@NonNull SocialPlatform platform);
}
