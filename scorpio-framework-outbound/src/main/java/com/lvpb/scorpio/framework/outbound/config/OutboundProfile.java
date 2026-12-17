package com.lvpb.scorpio.framework.outbound.config;

/**
 * 出站放行档位（enabled 之后才生效）。
 *
 * <p>缺省 {@link #STRICT}：必须有 yml 规则或 {@code OutboundWhitelistStore}，只放行命中。
 * {@link #PUBLIC} 须显式打开，只放行公网 HTTPS。{@link #PLATFORM} 在 strict 上再按租户行匹配。</p>
 *
 * @author lvpb
 * @since 2026-12-15
 */
public enum OutboundProfile {

    /**
     * 缺省。无 yml 规则且无 Store 时启动失败；有则只放行命中行。
     */
    STRICT,

    /**
     * 显式公网。不需要白名单；仍拒绝明文、私网、BLOCKED 与重定向。
     */
    PUBLIC,

    /**
     * 平台档。匹配规则与 strict 相同，并消费当前租户的 TENANT 行。
     */
    PLATFORM
}
