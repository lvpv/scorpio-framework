package com.lvpb.scorpio.framework.mq.outbox;

/**
 * Outbox 指标快照（SQL 实时聚合，零常驻状态）
 *
 * @param pending          待投递数（积压主指标）
 * @param processing       投递中数（稳态应接近 0——持续高=租约堆积）
 * @param failed           待重试数
 * @param dead             死信数（非零=需要人工介入）
 * @param oldestPendingAge 最老未投递记录年龄秒数（滞留时长——积压老化度）
 * @param deliveredToday   今日已送达数
 * @param failedToday      今日投递失败次数（含重试）
 * @author lvpb
 * @since 2026-12-02
 */
public record OutboxMetrics(
        long pending,
        long processing,
        long failed,
        long dead,
        long oldestPendingAge,
        long deliveredToday,
        long failedToday) {
}
