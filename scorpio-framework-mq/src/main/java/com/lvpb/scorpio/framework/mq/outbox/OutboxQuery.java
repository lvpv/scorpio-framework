package com.lvpb.scorpio.framework.mq.outbox;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * Outbox 管理查询条件（EventOutboxAdminService 门面入参）
 *
 * <p>门面内部按 tenantId 显式过滤（Outbox 实体不入租户插件——租户隔离是
 * 门面职责而非拦截器职责）。</p>
 *
 * @param tenantId       租户（非空——管理面强制租户隔离）
 * @param deliveryStatus 状态筛选（可空）
 * @param eventType      事件类型筛选（可空）
 * @param aggregateType  聚合类型筛选（可空）
 * @param aggregateId    聚合 ID 筛选（可空）
 * @param beginTime      时间范围起（可空）
 * @param endTime        时间范围止（可空）
 * @param pageNo         页码（1 起）
 * @param pageSize       页大小
 * @author lvpb
 * @since 2026-12-02
 */
public record OutboxQuery(
        Long tenantId,
        @Nullable OutboxStatus deliveryStatus,
        @Nullable String eventType,
        @Nullable String aggregateType,
        @Nullable Long aggregateId,
        @Nullable LocalDateTime beginTime,
        @Nullable LocalDateTime endTime,
        int pageNo,
        int pageSize) {
}
