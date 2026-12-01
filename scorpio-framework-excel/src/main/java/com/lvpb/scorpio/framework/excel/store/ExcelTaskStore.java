package com.lvpb.scorpio.framework.excel.store;

import com.lvpb.scorpio.framework.excel.constant.ExcelConstants;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Excel 任务 Store SPI（32 号 Q4/Q10——任务链的唯一持久化状态源。
 * B-5-4 削面：纯 SPI——官方 store.mybatis 实现已整删，实现归能力中心（L2）/
 * 业务自定义（L3），缺席时任务链防线 EXCEL_TASK_STORE_REQUIRED 显式失败）。
 *
 * <p><b>状态推进全部 CAS 形态</b>（WHERE 带前态条件）：认领 PENDING→RUNNING、
 * 终态推进 RUNNING→四终态——并发安全靠条件更新而非乐观锁版本号（轻量形态）。</p>
 *
 * @author lvpb
 */
public interface ExcelTaskStore {

    /**
     * 新建任务（PENDING）。
     *
     * @param task 任务（taskId 必填——调用方生成；id 回填）
     * @return 落库后（含 id）
     */
    ExcelTask insert(ExcelTask task);

    /**
     * 按任务号查（租户硬边界——用户校验在服务层三重校验）。
     *
     * @param tenantId 租户
     * @param taskId   任务号
     * @return 任务
     */
    Optional<ExcelTask> findByTaskId(Long tenantId, String taskId);

    /**
     * 认领（PENDING→RUNNING——CAS：仅 PENDING 态成功，置心跳与开始时刻）。
     *
     * @param tenantId 租户
     * @param taskId   任务号
     * @return true 认领成功（本 worker 执行）；false 已被他人认领或非 PENDING
     */
    boolean claimRunning(Long tenantId, String taskId);

    /**
     * 心跳（RUNNING 态续命——轮询兜底按此判定僵死）。
     *
     * @param tenantId 租户
     * @param taskId   任务号
     */
    void updateHeartbeat(Long tenantId, String taskId);

    /**
     * 更新进度（四计数——段检查点/批次边界处调用）。
     *
     * @param tenantId       租户
     * @param taskId         任务号
     * @param totalCount     总数（0=不更新）
     * @param successDelta   成功增量
     * @param failedDelta    失败增量
     * @param processedDelta 已处理增量
     */
    void updateProgress(Long tenantId, String taskId, long totalCount,
                        long successDelta, long failedDelta, long processedDelta);

    /**
     * 挂接产物 fileId（导入源/导出产物/错误报告——三槽位独立更新）。
     *
     * @param tenantId 租户
     * @param taskId   任务号
     * @param slot     槽位（source/result/errorReport）
     * @param fileId   文件号
     */
    void attachFile(Long tenantId, String taskId, FileSlot slot, String fileId);

    /**
     * 终态推进（RUNNING→SUCCESS/PARTIAL/FAILED/CANCELED——CAS：仅 RUNNING 态成功）。
     *
     * @param tenantId     租户
     * @param taskId       任务号
     * @param finalStatus  终态（SUCCESS/PARTIAL/FAILED/CANCELED）
     * @param errorMessage 失败原因（FAILED 用；null=无）
     */
    void markFinal(Long tenantId, String taskId, String finalStatus, @Nullable String errorMessage);

    /**
     * 请求取消（标记位——执行线程批次边界检查后自行推进 CANCELED）。
     *
     * @param tenantId 租户
     * @param taskId   任务号
     */
    void requestCancel(Long tenantId, String taskId);

    /**
     * 僵死回收候选（轮询兜底——RUNNING 且心跳超时的）。
     *
     * @param heartbeatDeadline 心跳早于此
     * @param limit             批上限
     * @return 候选集（回收语义批 6 定：置 FAILED 或重置 PENDING 重派）
     */
    List<ExcelTask> listStaleRunning(LocalDateTime heartbeatDeadline, int limit);

    /**
     * 未认领候选（轮询兜底——PENDING 且创建超时的：事件丢失的补认领）。
     *
     * @param createdDeadline 创建时间早于此
     * @param limit           批上限
     * @return 候选集（重新提交执行器认领）
     */
    List<ExcelTask> listPendingCreatedBefore(LocalDateTime createdDeadline, int limit);

    /**
     * 过期候选（清理线程——finishTime 或 createTime 早于锚且非终态清理已完成的）。
     *
     * @param now 当前时刻（与 expireAt 比较）
     * @param limit 批上限
     * @return 候选集
     */
    List<ExcelTask> listExpired(LocalDateTime now, int limit);

    /**
     * 置 {@link ExcelConstants#TASK_EXPIRED}（清理线程终态——过期锚命中）。
     *
     * @param tenantId 租户
     * @param taskId   任务号
     */
    void markExpired(Long tenantId, String taskId);

    /**
     * 物理删行（过期任务的行清理——保留期外）。
     *
     * <p>按租户+taskId 锚定（B-1b 契约语义化——不暴露物理行主键）。</p>
     */
    void deleteByTaskId(Long tenantId, String taskId);

    /**
     * 产物文件槽位（Q10 三 fileId）。
     */
    enum FileSlot {
        /**
         * 导入源文件
         */
        SOURCE,
        /**
         * 导出产物
         */
        RESULT,
        /**
         * 错误报告
         */
        ERROR_REPORT
    }
}
