package com.lvpb.scorpio.framework.excel.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * Excel 任务（32 号 Q4/Q10——七态任务链+进度四计数+三 fileId+过期锚）。
 *
 * <p><b>唯一持久化状态源</b>（Q4 修正裁决）：任务行是任务的唯一状态权威——
 * Spring 事件只是加速器（事件丢了轮询兜底认领）。<b>三 fileId</b>（Q10）：
 * source/result/error-report 全引用 file 中心（不存路径）。<b>过期锚</b>：
 * expireAt 到期清理线程置 EXPIRED+删 file（24h 可配 1-7d）。</p>
 *
 * @param id                 自增主键
 * @param tenantId           租户
 * @param taskId             任务号（32 位 String——防枚举，file 的 fileId 同款形态）
 * @param taskType           类型（IMPORT/EXPORT）
 * @param configKey          配置键（nullable——注解式/编程式无配置链）
 * @param status             七态（PENDING/RUNNING/SUCCESS/PARTIAL/FAILED/CANCELED/EXPIRED）
 * @param userId             触发用户（上下文恢复六步的锚之一）
 * @param paramsJson         业务参数快照（JSON——上下文恢复）
 * @param sourceFileId       导入源文件（异步导入才上传——P2-5 裁决）
 * @param resultFileId       导出产物（同步导出 null——P2-4 裁决即取即走不落存）
 * @param errorReportFileId  错误报告
 * @param totalCount         总数（进度四计数之一）
 * @param successCount       成功数
 * @param failedCount        失败数
 * @param processedCount     已处理数（进度锚——导入行数/导出行数）
 * @param errorMessage       失败原因（终态 FAILED 的用户可读段——不含敏感原文）
 * @param cancelFlag         取消标记（批次边界检查——记录 7 与分批检查点同边界）
 * @param heartbeatTime      心跳（轮询兜底的僵死判定锚——RUNNING 超时回收）
 * @param startTime          开始时刻
 * @param finishTime         终态时刻
 * @param expireAt           过期锚（清理线程）
 * @param createTime         创建时间
 * @param updateTime         更新时间
 * @author lvpb
 */
public record ExcelTask(
        Long id,
        Long tenantId,
        String taskId,
        String taskType,
        @Nullable String configKey,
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
}
