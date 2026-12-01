package com.lvpb.scorpio.framework.file.store;

import java.time.LocalDateTime;

/**
 * 空间占用聚合行（31 号 Q4-Ext——O(1) 维护换 O(1) 查询）。
 *
 * @author lvpb
 */
public record FileUsage(
        Long tenantId,
        String ownerType,
        Long ownerId,
        long usedBytes,
        long fileCount,
        LocalDateTime updateTime) {
}
