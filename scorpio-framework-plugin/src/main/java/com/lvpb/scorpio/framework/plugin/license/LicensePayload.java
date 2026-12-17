package com.lvpb.scorpio.framework.plugin.license;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/**
 * 离线许可载荷。文件从哪读、台账记在哪由调用方决定。
 *
 * @param keyId            验签 keyId
 * @param customerId       客户
 * @param installationId   安装标识，与调用方传入的期望值比对
 * @param pluginIds        许可覆盖的插件
 * @param featureCodes     开放的功能码
 * @param validUntil       过期时刻（ISO-8601）
 * @param maintenanceUntil 维保截止（ISO-8601，不单独决定降级）
 *
 * @author lvpb
 * @since 2026-12-15
 */
public record LicensePayload(
        String keyId,
        String customerId,
        String installationId,
        List<String> pluginIds,
        List<String> featureCodes,
        String validUntil,
        String maintenanceUntil) {

    /**
     * 空列表改为不可变空列表。
     */
    public LicensePayload {
        pluginIds = Objects.isNull(pluginIds) ? List.of() : List.copyOf(pluginIds);
        featureCodes = Objects.isNull(featureCodes) ? List.of() : List.copyOf(featureCodes);
    }
}
