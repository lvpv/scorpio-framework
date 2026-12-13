package com.lvpb.scorpio.framework.auth.satoken;

import cn.dev33.satoken.config.SaTokenConfig;

/**
 * 对官方唯一 {@link SaTokenConfig} 实例的就地定制（官方方式二合并态）。
 *
 * <p>按 {@link #getOrder()} 升序执行；不得 {@code new} 替换 Bean。</p>
 *
 * @author lvpb
 * @since 2026-12-13
 */
@FunctionalInterface
public interface SaTokenConfigCustomizer {

    /** 默认顺序（auth 产品默认用 0；oauth 覆盖用 100）。 */
    int DEFAULT_ORDER = 0;

    /**
     * @return 越小越先执行
     */
    default int getOrder() {
        return DEFAULT_ORDER;
    }

    /**
     * 就地修改已绑定 yml 的配置实例。
     *
     * @param config 官方唯一实例
     */
    void customize(SaTokenConfig config);
}
