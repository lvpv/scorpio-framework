package com.lvpb.scorpio.framework.job.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 任务执行日志 Store SPI（30 号 Q5/Q10——append-only 台账，框架写框架读；
 * B-5-2 削面——纯 SPI，实现归能力中心/业务）。
 *
 * @author lvpb
 */
public interface JobLogStore {

    /**
     * 追加执行记录（ACCEPTED 态——执行链入口）。
     *
     * @param record 记录（id 由实现生成回填）
     * @return 落库后记录（含 id）
     */
    JobLogRecord append(JobLogRecord record);

    /**
     * 标记运行（RUNNING——执行开始）。
     *
     * @param executionId 执行 ID
     */
    void markRunning(Long executionId);

    /**
     * 更新重试计数（退避重投后——Q7：同记录 retry_count 累计）。
     *
     * @param executionId 执行 ID
     * @param retryCount  当前次数
     */
    void updateRetryCount(Long executionId, int retryCount);

    /**
     * 标记终态（SUCCESS/FAILED/SKIPPED——Q8）。
     *
     * @param executionId 执行 ID
     * @param status      终态
     * @param result      结果摘要（截断后）
     * @param exceptionMsg 异常摘要（截断后）
     * @param endTime     结束时间
     * @param durationMs  耗时
     */
    void markTerminal(Long executionId, String status, @Nullable String result,
                      @Nullable String exceptionMsg, LocalDateTime endTime, long durationMs);

    /**
     * 心跳 touch（RUNNING 态更新 heartbeat_time——append/refire 时顺带——Q8 判时锚）。
     *
     * @param executionId 执行 ID
     */
    void touchHeartbeat(Long executionId);

    /**
     * 悬挂恢复（启动对账——RUNNING 且超时 → FAILED[Q8 UPDATE 竞争]）。
     *
     * @param before 更新时间早于此的 RUNNING 判悬挂
     * @return 恢复条数
     */
    int recoverHanging(LocalDateTime before);

    /**
     * 最近执行日志（管理端）。
     *
     * @param jobConfigId 任务 ID；null=全部
     * @param limit       条数上限
     * @return 新→旧
     */
    List<JobLogRecord> listRecent(@Nullable Long jobConfigId, int limit);

    /**
     * 清理过期（留存三层判定归调用方分组——按任务组批量删[Q10 评审记录 8]）。
     *
     * @param jobConfigId 任务配置 ID（该任务生效留存期的归属）
     * @param before      start_time 早于此删除
     * @param limit       批上限
     * @return 清理条数
     */
    int cleanExpired(@Nullable Long jobConfigId, LocalDateTime before, int limit);

    /**
     * 全局留存清理（排除有独立留存天数的任务）。
     *
     * @param before          start_time 早于此删除
     * @param excludeConfigIds 任务级留存的配置 ID
     * @param limit           批上限
     * @return 清理条数
     */
    int cleanGlobalExpired(LocalDateTime before, List<Long> excludeConfigIds, int limit);

    /**
     * 查执行记录（管理端详情/告警详情入口）。
     *
     * @param executionId 执行 ID
     * @return 记录
     */
    Optional<JobLogRecord> findById(Long executionId);

    /**
     * 任务级留存配置批量拉取（清理任务按配置分组[Q10 三层]）。
     *
     * @return 有独立留存期的配置集（logRetentionDays 非空）
     */
    List<JobConfig> listRetentionConfigs();
}
