package com.lvpb.scorpio.framework.file.spi;

import org.jspecify.annotations.Nullable;

/**
 * 文件访问裁决上下文（31 号 Q4——当前请求侧的裁决输入）。
 *
 * @param tenantId  当前租户
 * @param userId    当前用户（匿名为 null）
 * @param admin     是否管理员
 * @param requestId 请求标识（审计联动）
 * @author lvpb
 */
public record FileAccessContext(
        Long tenantId,
        @Nullable Long userId,
        boolean admin,
        @Nullable String requestId) {
}
