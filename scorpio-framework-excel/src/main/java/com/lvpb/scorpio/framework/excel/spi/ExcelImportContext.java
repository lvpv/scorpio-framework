package com.lvpb.scorpio.framework.excel.spi;

import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 导入上下文（32 号 Q5——handler 消费的执行环境）。
 *
 * @param tenantId  租户（worker 恢复或请求线程透传）
 * @param userId    触发用户
 * @param taskId    异步任务 ID（同步导入为 null——handler 判 null 区分链路）
 * @param params    业务参数（任务提交时的快照）
 * @author lvpb
 */
public record ExcelImportContext(
        Long tenantId,
        @Nullable Long userId,
        @Nullable String taskId,
        Map<String, Object> params) {
}
