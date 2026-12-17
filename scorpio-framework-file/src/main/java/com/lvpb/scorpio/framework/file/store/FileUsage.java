package com.lvpb.scorpio.framework.file.store;

import java.time.LocalDateTime;

/**
 * 空间占用聚合行（O(1) 维护换 O(1) 查询）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public record FileUsage(
        Long tenantId,
        String ownerType,
        Long ownerId,
        long usedBytes,
        long fileCount,
        LocalDateTime updateTime) {
}
