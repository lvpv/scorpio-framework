package com.lvpb.scorpio.framework.mq.outbox;

import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.Optional;

/**
 * Outbox 管理查询（可选）。
 *
 * <p>没有 Bean 不影响投递。L1 不提供 REST。{@link #metrics} 必须按真实行计数。</p>
 *
 * @author lvpb
 * @since 2026-12-16
 */
public interface OutboxAdminStore {

    /**
     * 分页。
     *
     * @param query 条件
     * @return 当前页
     */
    List<OutboxRecord> page(OutboxQuery query);

    /**
     * 命中总数。
     *
     * @param query 条件
     * @return 总数
     */
    long count(OutboxQuery query);

    /**
     * 按事件 ID 查一条。
     *
     * @param tenantId 租户，允许 null
     * @param eventId  事件 ID
     * @return 记录
     */
    Optional<OutboxRecord> findByEventId(Long tenantId, String eventId);

    /**
     * FAILED/DEAD 重置为 PENDING。
     *
     * @param tenantId 租户
     * @param eventId  事件 ID
     * @return 是否重置到一行
     */
    boolean markPendingForRetry(Long tenantId, String eventId);

    /**
     * 把该租户全部 DEAD 放回 PENDING。
     *
     * @param tenantId 租户
     * @return 放行条数
     */
    int replayDead(Long tenantId);

    /**
     * 按当前行实时聚合。不允许不查行就返回全 0。
     *
     * @param tenantId 租户
     * @return 指标
     */
    @NonNull
    OutboxMetrics metrics(Long tenantId);
}
