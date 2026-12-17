package com.lvpb.scorpio.framework.excel.spi;

import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 任务导出查询上下文。无租户时 {@link #tenantId()} 为 null。
 *
 * @param tenantId    租户
 * @param userId      触发用户
 * @param taskId 任务号
 * @param queryParams 提交时的参数快照
 * @author lvpb
 * @since 2026-12-02
 */
public record ExcelQueryContext(
        @Nullable Long tenantId,
        @Nullable Long userId,
        @Nullable String taskId,
        Map<String, Object> queryParams) {
}
