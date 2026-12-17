package com.lvpb.scorpio.framework.mq.outbox;

import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox 存储 SPI。生产实现由使用方提供，框架不提供内存 Bean。
 *
 * <p>可靠档必须有本 SPI 和调度器，否则启动失败。local 档不落账。
 * 管理查询见 {@link OutboxAdminStore}，没有它不影响投递。</p>
 *
 * <p><b>认领行为</b>：</p>
 * <ul>
 *   <li>同一行互斥认领；租约过期后可再认领</li>
 * <li>同聚合更小序号未 DELIVERED（含 PENDING/PROCESSING/FAILED/DEAD）时，较大序号不可认领</li>
 *   <li>FAILED 未到 nextRetryTime 不可认领；DEAD 不被 claimBatch 领走</li>
 *   <li>availableAt 未到不可认领</li>
 *   <li>{@code mark*} 在租约不再属于该 owner 时返回 false，且不改状态</li>
 * </ul>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface OutboxStore {

    /**
     * 写入一条。同一租户 + eventId 再次写入视为幂等，不新增行。主键为空时由实现分配，平台沿用已有 CosId。
     *
     * @param record 记录
     */
    void insert(OutboxRecord record);

    /**
     * 批量写入，与调用方同一事务。
     *
     * @param records 记录
     */
    void insertBatch(List<OutboxRecord> records);

    /**
     * 分配聚合序号。返回值是已分配的最后一个序号（从 1 起）。
     * {@code tenantId} 允许 null，不得改写成平台租户。
     *
     * @param tenantId      租户
     * @param aggregateType 聚合类型
     * @param aggregateId   聚合 ID
     * @return 新序号
     */
    long nextSequence(@Nullable Long tenantId, String aggregateType, Long aggregateId);

    /**
     * 认领一批可投递记录，并写成 PROCESSING + 当前 owner。
     *
     * @param owner 进程级认领者
     * @param limit 上限
     * @param lease 租约
     * @return 已认领记录
     */
    List<OutboxRecord> claimBatch(String owner, int limit, Duration lease);

    /**
     * 仅当前 owner 且仍为 PROCESSING 时标 DELIVERED。
     *
     * @param id    主键
     * @param owner 认领者
     * @return 租约仍属于该 owner 时 true
     */
    boolean markDelivered(Long id, String owner);

    /**
     * 仅当前 owner 且仍为 PROCESSING 时标 FAILED。
     *
     * @param id            主键
     * @param owner         认领者
     * @param retryCount    累计次数
     * @param nextRetryTime 下次可认领时间
     * @param errorType     异常类型
     * @return 租约仍属于该 owner 时 true
     */
    boolean markRetry(Long id, String owner, int retryCount, LocalDateTime nextRetryTime, String errorType);

    /**
     * 仅当前 owner 且仍为 PROCESSING 时标 DEAD。
     *
     * @param id         主键
     * @param owner      认领者
     * @param retryCount 累计次数
     * @param errorType  异常类型
     * @return 租约仍属于该 owner 时 true
     */
    boolean markDead(Long id, String owner, int retryCount, String errorType);

    /**
     * 仅当前 owner 且 PROCESSING 时刷新 lock_time。
     *
     * @param id    主键
     * @param owner 认领者
     * @param lease 可见性超时
     * @return 刷新成功 true；否则 false 且状态不变
     */
    boolean renewLease(Long id, String owner, Duration lease);

    /**
     * 清理过期 DELIVERED。
     *
     * @param before 此时间前送达的删除
     * @param limit  批上限
     * @return 删除行数
     */
    int cleanupDelivered(LocalDateTime before, int limit);

    /**
     * 账本是否可写。缺省认为可用。
     *
     * @return true 可写
     */
    default boolean tablePresent() {
        return true;
    }
}
