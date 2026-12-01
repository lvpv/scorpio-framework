package com.lvpb.scorpio.framework.mq.outbox;

import lombok.Data;
import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 领域事件 Outbox 记录（27 号 Q2/Q8——框架运行时设施台账，业务只读不写）
 *
 * <p><b>B-5 裁决（m22265）</b>：本类自 store.mybatis 迁出后为纯 SPI 契约 POJO——
 * 去 mybatis-plus 注解与 BaseEntity 继承，字段面与既有表结构一一对应（能力中心
 * 实现方自行映射 ORM；tenant_id 是普通字段非租户改写锚点，调度器线程无租户
 * 上下文不参与行级改写）。历史语义（Q2 自管列/不编造系统用户）由实现方延续。</p>
 *
 * <p>headers 列已裁决砍除（Q8 最小面——DomainEvent 字段即事件全部内容）。</p>
 *
 * @author lvpb
 */
@Data
public class OutboxRecord implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * 账本表名（能力中心建表/查询锚点——表结构归实现方）
     */
    public static final String TABLE_NAME = "scorpio_event_outbox";

    /**
     * 主键（实现方自增分配——投递顺序天然有序）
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
     * 事件完整 JSON（独立 mapper 零定制协议——Q8）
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
     * 延迟投递闹钟（available_at = 发布时刻 + delay——Q3）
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
     * 最近失败类型（只存异常类型不存原文——35 号 §5.12 安全红线）
     */
    @Nullable
    private String lastError;

    /**
     * 链路追踪 ID（发布时刻快照——投递线程上下文重建源）
     */
    @Nullable
    private String traceId;
}
