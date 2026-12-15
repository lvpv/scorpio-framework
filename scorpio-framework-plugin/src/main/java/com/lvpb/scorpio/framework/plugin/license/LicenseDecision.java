package com.lvpb.scorpio.framework.plugin.license;

import org.jspecify.annotations.Nullable;

/**
 * 许可验签结果。失败时 {@code useCommunity} 为 true，不抛异常。
 *
 * @param useCommunity 是否按社区版运行
 * @param detail       原因
 * @param payload      验签通过时的载荷
 */
public record LicenseDecision(boolean useCommunity, String detail, @Nullable LicensePayload payload) {

    public static LicenseDecision community(String detail) {
        return new LicenseDecision(true, detail, null);
    }

    public static LicenseDecision licensed(LicensePayload payload) {
        return new LicenseDecision(false, "licensed", payload);
    }
}
