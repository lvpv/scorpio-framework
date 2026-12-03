package com.lvpb.scorpio.framework.auth.spi.satoken;

import org.jspecify.annotations.Nullable;

/**
 * Sa-Token 可运营设置 SPI（可选——业务从 DB 加载）。
 *
 * <p>缺省不实现：仅用 {@code @Bean @Primary SaTokenConfig} 框架基线（官方方式 2）。
 * 实现后由 {@code SaTokenSettingsManager#install()} 覆盖到策略持有的配置，并挂
 * {@code SaStrategy.setGetSaTokenConfig}（官方 DB 动态方案）。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@FunctionalInterface
public interface SaTokenSettingsProvider {

    /**
     * @return 设置；null 表示本次不覆盖
     */
    @Nullable
    SaTokenSettings load();
}
