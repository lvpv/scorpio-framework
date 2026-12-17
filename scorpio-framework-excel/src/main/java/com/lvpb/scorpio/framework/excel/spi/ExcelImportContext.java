package com.lvpb.scorpio.framework.excel.spi;

import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 导入上下文。无租户时 {@link #tenantId()} 保持 null，禁止写成 1。
 *
 * @param tenantId 租户；无租户上下文时为 null
 * @param userId   触发用户
 * @param taskId 异步任务号；同步导入为 null
 * @param params   业务参数
 * @author lvpb
 * @since 2026-12-02
 */
public record ExcelImportContext(
        @Nullable Long tenantId,
        @Nullable Long userId,
        @Nullable String taskId,
        Map<String, Object> params) {
}
