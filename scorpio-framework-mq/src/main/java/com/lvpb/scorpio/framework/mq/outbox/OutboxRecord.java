package com.lvpb.scorpio.framework.mq.outbox;

import lombok.Data;
import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 领域事件 Outbox 记录（框架运行时设施台账，业务只读不写）
 *
 * <p>纯数据契约，不含持久化注解。{@code tenantId} 按事件原值保存，调度线程不改写租户。
 * 事件内容以领域事件字段为准，不另存 headers。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Data
public class OutboxRecord implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 账本表名。建表和查询按这个名字对齐，表结构由实现方维护
     */
    public static final String TABLE_NAME = "scorpio_event_outbox";

    /**
     * 主键（使用方分配，不是数据库自增）
     */
    private Long id;

    /**
     * 租户 ID（框架自管普通列——发布时刻事件携带值）
     */
    private Long tenantId;

    /**
     * 事件 ID（全局唯一——消费幂等依据；唯一键 tenant_id+event_id）
     */
    private String eventId;

    /**
     * 事件类型码（@DomainEventType.value）
     */
    private String eventType;

    /**
     * 事件协议版本（@DomainEventVersion.value）
     */
    private Integer eventVersion;

    /**
     * 事件来源标识（业务发布时携带——core 不自动编造）
     */
    @Nullable
    private String source;

    /**
     * 聚合根类型（可空——无聚合事件不参与排序）
     */
    @Nullable
    private String aggregateType;

    /**
     * 聚合根 ID（可空）
     */
    @Nullable
    private Long aggregateId;

    /**
     * 聚合内序号（scorpio_event_sequence 行锁分配——同聚合按序投递）
     */
    @Nullable
    private Long aggregateSequence;

    /**
     * 事件完整 JSON（独立 mapper 零定制协议）
     */
    private String payload;

    /**
     * 载荷校验和（完整性校验——管理面排障用）
     */
    private String checksum;

    /**
     * 投递状态（五态机）
     */
    private OutboxStatus deliveryStatus;

    /**
     * 已重试次数
     */
    private Integer retryCount;

    /**
     * 下次可重试时间（退避到期回到可认领池）
     */
    @Nullable
    private LocalDateTime nextRetryTime;

    /**
     * 延迟投递闹钟（available_at = 发布时刻 + delay）
     */
    private LocalDateTime availableAt;

    /**
     * 认领者（实例标识——租约持有者）
     */
    @Nullable
    private String lockOwner;

    /**
     * 认领时间（租约起算——过期其他实例可接管）
     */
    @Nullable
    private LocalDateTime lockTime;

    /**
     * 送达时间（retention 清理锚点）
     */
    @Nullable
    private LocalDateTime deliveredTime;

    /**
     * 最近失败类型。只存异常类型，不存异常原文
     */
    @Nullable
    private String lastError;

    /**
     * 链路追踪 ID（发布时刻快照——投递线程上下文重建源）
     */
    @Nullable
    private String traceId;
}
