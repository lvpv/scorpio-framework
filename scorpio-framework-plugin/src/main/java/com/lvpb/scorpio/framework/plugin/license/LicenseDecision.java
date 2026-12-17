package com.lvpb.scorpio.framework.plugin.license;

import org.jspecify.annotations.Nullable;

/**
 * 许可验签结果。失败时 {@code useCommunity} 为 true，不抛异常。
 *
 * @param useCommunity 是否按社区版运行
 * @param detail       原因
 * @param payload      验签通过时的载荷
 *
 * @author lvpb
 * @since 2026-12-15
 */
public record LicenseDecision(boolean useCommunity, String detail, @Nullable LicensePayload payload) {

    /**
     * 返回社区版决策。
     *
     * @param detail 明细
     * @return 新的实例
     */
    public static LicenseDecision community(String detail) {
        return new LicenseDecision(true, detail, null);
    }

    /**
     * 返回已许可决策。
     *
     * @param payload 载荷
     * @return 新的实例
     */
    public static LicenseDecision licensed(LicensePayload payload) {
        return new LicenseDecision(false, "licensed", payload);
    }
}
