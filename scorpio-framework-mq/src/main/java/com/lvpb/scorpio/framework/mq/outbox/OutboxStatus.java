package com.lvpb.scorpio.framework.mq.outbox;

/**
 * Outbox 投递状态机（五态，varchar 存储可读性优先）
 *
 * <pre>
 * PENDING ──认领──▶ PROCESSING ──成功──▶ DELIVERED ──(retention 清理 DELETE)
 *    ▲                 │
 *    │                 └──失败──▶ FAILED ──退避到期──▶ PENDING（认领重试）
 *    │                                   └──超 max-retries──▶ DEAD（阻塞同聚合，人工重放回 PENDING）
 *    └─────────────人工 retry/replayDead──────────────┘
 * </pre>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public enum OutboxStatus {

    /**
     * 待投递（写入即此态）
     */
    PENDING,

    /**
     * 投递中（已认领+持租约）
     */
    PROCESSING,

    /**
     * 已送达（retention 后物理清理）
     */
    DELIVERED,

    /**
     * 待重试（退避到期回到可认领池）
     */
    FAILED,

    /**
     * 死信（超重试上限——阻塞同聚合后续，人工处置）
     */
    DEAD
}
