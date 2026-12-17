package com.lvpb.scorpio.framework.oauth.config;

import cn.dev33.satoken.config.SaTokenConfig;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenConfigCustomizer;
import com.lvpb.scorpio.framework.auth.satoken.SaTokenProductDefaults;

/**
 * oauth 启用时覆盖与双票冲突的 auth/Sa-Token 项：强制 {@code autoRenew=false}。
 *
 * <p>绝对 access 寿命由客户端 access TTL / 登录参数负责；禁止靠鉴权路径滑动活跃窗口续命。
 * 本覆盖高于 yml 与产品默认，且不在 SPI 热刷字段内，{@code refresh()} 冲不掉。</p>
 *
 * @author lvpb
 * @since 2026-12-13
 */
public class OauthAuthSettingsOverlay implements SaTokenConfigCustomizer {

    /** 晚于 {@link SaTokenProductDefaults} */
    public static final int ORDER = 100;

    /**
     * 返回顺序。数值越小越先执行。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public int getOrder() {
        return ORDER;
    }

    /**
     * 按产品规则调整 Sa-Token 配置。
     *
     * {@inheritDoc}
     *
     * @param config 配置
     */
    @Override
    public void customize(SaTokenConfig config) {
        config.setAutoRenew(false);
    }
}
