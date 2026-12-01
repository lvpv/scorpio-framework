package com.lvpb.scorpio.framework.mq.outbox;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Outbox 存储 SPI（27 号 Q2——可选 SPI，官方 Mybatis 实现随 mq 条件装配）
 *
 * <p><b>SPI 归属（B-5 裁决 m22265）</b>：官方 mybatis 实现已整体删除——本接口是
 * 纯 SPI，由能力中心（L2）提供实现 Bean；缺席时无 Bean——EventBus 的
 * RELIABLE 三方法按 Q1 双防线拒绝（运行时抛 core 钉死码）。
 * {@code scorpio.mq.outbox.enabled=true} 且无本 SPI → 启动失败（防线 1）。</p>
 *
 * <p><b>实现方契约</b>：</p>
 * <ul>
 *   <li>insert/insertBatch/nextSequence 必须在<b>调用方事务内</b>执行
 *       （EventBus 直接经 Mapper 走业务事务——官方实现不得自带事务边界）</li>
 *   <li>claimBatch 必须 FOR UPDATE SKIP LOCKED + 短事务（独立事务边界——
 *       认领与业务事务无关）+ 聚合阻塞过滤（同聚合序号更小且未 DELIVERED
 *       的记录存在则跳过——Q5 宁停勿乱）+ 租约过期重认领</li>
 *   <li>状态标记（markXxx）独立小事务，失败容错由调度器兜</li>
 * </ul>
 *
 * @author lvpb
 */
public interface OutboxStore {

    // ==================== 写入（EventBus——调用方事务内） ====================

    /**
     * 写入待投递记录（发布方业务事务内）。
     *
     * @param record 记录（deliveryStatus 由调用方置 PENDING）
     */
    void insert(OutboxRecord record);

    /**
     * 批量写入（Q3：全成全败——同调用方事务）。
     *
     * @param records 记录集
     */
    void insertBatch(List<OutboxRecord> records);

    /**
     * 聚合序号分配（Q5——聚合维度单调递增、行锁防并发抢号；调用方事务内）。
     * 实现细节（序号存储形态）归实现方——契约不暴露。
     *
     * @param tenantId      租户
     * @param aggregateType 聚合类型
     * @param aggregateId    聚合 ID
     * @return 新序号（1 起）
     */
    long nextSequence(Long tenantId, String aggregateType, Long aggregateId);

    // ==================== 调度（独立短事务） ====================

    /**
     * 认领一批可投递记录（SKIP LOCKED + 租约 + 聚合阻塞过滤）。
     *
     * <p>认领即标记 PROCESSING + 写租约（owner/lockTime=now）——调用方拿到
     * 的记录已持有租约。</p>
     *
     * @param owner 认领实例标识
     * @param limit 批量上限
     * @param lease 租约时长（过期可被他实例接管）
     * @return 已认领记录（已标记 PROCESSING）
     */
    List<OutboxRecord> claimBatch(String owner, int limit, Duration lease);

    /**
     * 标记送达（DELIVERED + deliveredTime）。
     *
     * @param id 记录 ID
     */
    void markDelivered(Long id, String owner);

    /**
     * 标记重试（FAILED + retryCount + nextRetryTime）。
     *
     * @param id            记录 ID
     * @param retryCount     累计重试次数
     * @param nextRetryTime 下次可重试时间（退避表计算）
     * @param errorType     失败异常类型（不存原文）
     */
    void markRetry(Long id, String owner, int retryCount, LocalDateTime nextRetryTime, String errorType);

    /**
     * 标记死信（DEAD——阻塞同聚合，人工处置）。
     *
     * @param id        记录 ID
     * @param retryCount 累计重试次数
     * @param errorType 失败异常类型
     */
    void markDead(Long id, String owner, int retryCount, String errorType);

    /**
     * 清理过期 DELIVERED 记录（retention 物理删除——Q4 小批自平衡）。
     *
     * @param before 此时间前送达的删除
     * @param limit   批上限
     * @return 实际清理行数
     */
    int cleanupDelivered(LocalDateTime before, int limit);

    // ==================== 管理（AdminService 门面） ====================

    /**
     * 分页查询（门面显式租户过滤——Q9）。
     *
     * @param query 查询条件
     * @return 分页记录
     */
    List<OutboxRecord> page(OutboxQuery query);

    /**
     * 查询总数（分页配套）。
     *
     * @param query 查询条件
     * @return 命中总数
     */
    long count(OutboxQuery query);

    /**
     * 按 eventId 查单条（管理端详情）。
     *
     * @param tenantId 租户
     * @param eventId  事件 ID
     * @return 记录（可空）
     */
    Optional<OutboxRecord> findByEventId(Long tenantId, String eventId);

    /**
     * 单条人工重试（FAILED/DEAD → PENDING，重置退避与计数——Q9 全新机会）。
     *
     * @param tenantId 租户
     * @param eventId  事件 ID
     * @return true 成功重置
     */
    boolean markPendingForRetry(Long tenantId, String eventId);

    /**
     * 死信批量重放（修复消费者后一键放行）。
     *
     * @param tenantId 租户
     * @return 重放条数
     */
    int replayDead(Long tenantId);

    /**
     * 指标聚合（SQL 实时——Q9 零常驻状态）。
     *
     * @param tenantId 租户
     * @return 指标快照
     */
    @NonNull
    OutboxMetrics metrics(Long tenantId);

    /**
     * 账本是否可用（探测——装配期自动建表等前置动作的探针）。
     *
     * @return true 表在场可写
     */
    default boolean tablePresent() {
        return true;
    }
}
