package com.lvpb.scorpio.framework.excel.store;

import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * Excel 任务。列与规则以 JSON 快照随任务走，执行时不再查配置表。
 *
 * @param id                主键（内存实现为进程内序号）
 * @param tenantId          租户；无租户时为 null
 * @param taskId            任务号
 * @param taskType          IMPORT / EXPORT
 * @param bindingCode       导入 handler code 或导出数据源 code
 * @param columnsJson       列快照 JSON
 * @param rulesJson         导入规则快照 JSON
 * @param sheetName         sheet 名
 * @param fileName          产物文件名（不含路径）
 * @param status            七态
 * @param userId            触发用户
 * @param paramsJson        参数快照
 * @param sourceFileId      导入源文件
 * @param resultFileId      导出产物
 * @param errorReportFileId 错误报告
 * @param totalCount        总数
 * @param successCount      成功数
 * @param failedCount       失败数
 * @param processedCount    已处理数
 * @param errorMessage      失败原因
 * @param cancelFlag        是否已请求取消
 * @param heartbeatTime     心跳
 * @param startTime         开始
 * @param finishTime        结束
 * @param expireAt          过期锚
 * @param createTime        创建
 * @param updateTime        更新
 * @author lvpb
 */
public record ExcelTask(
        @Nullable Long id,
        @Nullable Long tenantId,
        String taskId,
        String taskType,
        @Nullable String bindingCode,
        @Nullable String columnsJson,
        @Nullable String rulesJson,
        @Nullable String sheetName,
        @Nullable String fileName,
        String status,
        @Nullable Long userId,
        @Nullable String paramsJson,
        @Nullable String sourceFileId,
        @Nullable String resultFileId,
        @Nullable String errorReportFileId,
        long totalCount,
        long successCount,
        long failedCount,
        long processedCount,
        @Nullable String errorMessage,
        boolean cancelFlag,
        @Nullable LocalDateTime heartbeatTime,
        @Nullable LocalDateTime startTime,
        @Nullable LocalDateTime finishTime,
        @Nullable LocalDateTime expireAt,
        LocalDateTime createTime,
        LocalDateTime updateTime) {

    /**
     * 新建 PENDING 任务。
     *
     * @return 未落库的任务
     */
    public static ExcelTask pending(@Nullable Long tenantId, String taskId, String taskType,
                                    @Nullable String bindingCode, @Nullable String columnsJson,
                                    @Nullable String rulesJson, @Nullable String sheetName,
                                    @Nullable String fileName, @Nullable Long userId,
                                    @Nullable String paramsJson, @Nullable String sourceFileId,
                                    @Nullable LocalDateTime expireAt) {
        LocalDateTime now = LocalDateTime.now();
        return new ExcelTask(null, tenantId, taskId, taskType, bindingCode, columnsJson, rulesJson,
                sheetName, fileName, ExcelConstants.TASK_PENDING, userId, paramsJson, sourceFileId,
                null, null, 0, 0, 0, 0, null, false, null, null, null, expireAt, now, now);
    }
}
