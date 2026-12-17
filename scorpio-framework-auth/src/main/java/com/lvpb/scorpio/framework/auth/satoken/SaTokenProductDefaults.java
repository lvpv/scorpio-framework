package com.lvpb.scorpio.framework.auth.satoken;

import cn.dev33.satoken.config.SaTokenConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.bind.BindResult;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

/**
 * auth 产品默认：钉死前端契约字段；对其余三项仅在 yml 未绑定时填空。
 *
 * <p>不写 {@code autoRenew}/{@code timeout}/{@code activeTimeout} 等——跟官方构造默认与
 * {@code sa-token.*} yml；oauth 冲突项由 oauth 模块 Customizer 覆盖。</p>
 *
 * @author lvpb
 * @since 2026-12-13
 */
@RequiredArgsConstructor
public class SaTokenProductDefaults implements SaTokenConfigCustomizer {

    /** 先于 oauth overlay */
    public static final int ORDER = 0;

    private final Environment environment;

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
        applyPinned(config);
        applyFillIfAbsent(config);
    }

    /** 钉死：yml 盖不掉（头名仍可由 DB SPI bootstrap 再盖）。 */
    static void applyPinned(SaTokenConfig config) {
        config.setTokenName(SaTokenSettingsManager.BASELINE_TOKEN_NAME);
        config.setTokenPrefix(SaTokenSettingsManager.BASELINE_TOKEN_PREFIX);
        config.setIsReadHeader(true);
        config.setIsReadBody(false);
    }

    /** 填空：Environment 已绑定该键则以 yml 为准。 */
    void applyFillIfAbsent(SaTokenConfig config) {
        if (!isBound("sa-token.is-read-cookie")) {
            config.setIsReadCookie(false);
        }
        if (!isBound("sa-token.is-concurrent")) {
            config.setIsConcurrent(false);
        }
        if (!isBound("sa-token.is-share")) {
            config.setIsShare(true);
        }
    }

    private boolean isBound(String propertyName) {
        BindResult<Object> bound = Binder.get(environment).bind(propertyName, Object.class);
        return bound.isBound();
    }
}
