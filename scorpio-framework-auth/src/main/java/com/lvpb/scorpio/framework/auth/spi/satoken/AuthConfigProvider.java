package com.lvpb.scorpio.framework.auth.spi.satoken;

import org.jspecify.annotations.Nullable;

/**
 * Sa-Token 可运营设置 SPI（可选——业务从 DB 加载）。
 *
 * <p>缺省不实现：仅官方 {@code SaTokenConfig}（{@code sa-token.*} yml）+ auth 产品默认
 * Customizer。实现后由 {@code SaTokenSettingsManager#install()} 覆盖到同一配置实例，并挂
 * {@code SaStrategy.setGetSaTokenConfig}（官方 DB 动态方案）。</p>
 *
 * <p>热刷仅动态 5 项（timeout / activeTimeout / concurrent / share / maxLoginCount）；
 * tokenName / tokenPrefix 仅 bootstrap，改后需重启。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@FunctionalInterface
public interface AuthConfigProvider {

    /**
     * @return 设置；null 表示本次不覆盖
     */
    @Nullable
    AuthConfig load();
}
