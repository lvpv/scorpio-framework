package com.lvpb.scorpio.framework.auth.spi.satoken;

import org.jspecify.annotations.Nullable;

/**
 * Sa-Token 可运营设置快照（由 SPI 从 DB 加载后写入 {@code SaManager.getConfig()}，
 * <b>不</b>改 Spring Environment / yml）。
 *
 * <h3>生效分级</h3>
 * <ul>
 *   <li><b>重启</b>：{@link #tokenName()}、{@link #tokenPrefix()}——仅启动 bootstrap 写入</li>
 *   <li><b>动态·全局</b>：{@link #concurrent()}、{@link #share()}、{@link #maxLoginCount()}</li>
 *   <li><b>动态·登录</b>：{@link #timeoutSeconds()}、{@link #activeTimeoutSeconds()}——
 *       热刷同步全局，登录时经 {@code SaLoginParameter} 打入会话</li>
 * </ul>
 *
 * <p>null = 不覆盖（保留框架基线或当前内存值）。</p>
 *
 * @param tokenName            请求头名（重启）
 * @param tokenPrefix          前缀（重启；空串=无前缀）
 * @param timeoutSeconds       有效期秒；-1 永久（动态·登录）
 * @param activeTimeoutSeconds 无操作失效秒；-1 不限（动态·登录）
 * @param concurrent           同端并发；false=互斥（动态·全局）
 * @param share                是否共用 token（动态·全局）
 * @param maxLoginCount        同账号最大登录数；-1 不限（动态·全局）
 * @author lvpb
 * @since 2026-12-03
 */
public record SaTokenSettings(
        @Nullable String tokenName,
        @Nullable String tokenPrefix,
        @Nullable Long timeoutSeconds,
        @Nullable Long activeTimeoutSeconds,
        @Nullable Boolean concurrent,
        @Nullable Boolean share,
        @Nullable Integer maxLoginCount) {

    /**
     * @return 全 null（不覆盖）
     */
    public static SaTokenSettings empty() {
        return new SaTokenSettings(null, null, null, null, null, null, null);
    }
}
