package com.lvpb.scorpio.framework.core.event;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.TraceContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 领域事件抽象基类（Q-F1-13）
 *
 * <p><b>框架自动填充</b>（构造时）：eventId(UUID)/timestamp/tenantId/userId/traceId
 * ——取自当前上下文；eventType/eventVersion 由类上的
 * {@link DomainEventType}/{@link DomainEventVersion} 注解解析填充。</p>
 *
 * <p><b>业务携带</b>（发布前 setter 设置）：source（事件来源标识——TODO(规格对齐)：
 * 规格记"框架填 source"，但 core 层无应用身份可依（不依赖 Spring 启动环境），
 * 实现为业务/mq 发布时携带，core 不自动编造）/ aggregateId / aggregateType。</p>
 *
 * <p>投递模式（LOCAL/RELIABLE/BROADCAST/DELAYED）由调用的
 * {@link EventBus} 方法决定，不在事件上存字段。</p>
 *
 * @author lvpb
 */
@Getter
public abstract class DomainEvent {

    /**
     * 事件 ID（框架填：UUID）
     */
    private String eventId;

    /**
     * 租户 ID（框架填：发布时 TenantContext）
     */
    private Long tenantId;

    /**
     * 触发用户 ID（框架填：发布时 UserContext）
     */
    private Long userId;

    /**
     * 事件来源标识（业务/mq 发布时携带；core 不自动编造）
     */
    @Setter
    private String source;

    /**
     * 链路追踪 ID（框架填：发布时 TraceContext，允许 null）
     */
    private String traceId;

    /**
     * 事件时间（框架填：构造时刻）
     */
    private LocalDateTime timestamp;

    /**
     * 事件类型码（注解解析填充，@DomainEventType.value）
     */
    private String eventType;

    /**
     * 事件结构版本（注解解析填充，@DomainEventVersion.value，缺省 1）
     */
    private Integer eventVersion;

    /**
     * 聚合根 ID（业务发布时携带）
     */
    @Setter
    private Long aggregateId;

    /**
     * 聚合根类型（业务发布时携带，如 "Order"）
     */
    @Setter
    private String aggregateType;

    protected DomainEvent() {
        fillDefaults();
    }

    /**
     * 按当前上下文补全框架填充字段（构造时自动调用一次）。
     *
     * <p>警告：再次调用会<b>重新签发</b> eventId 与 timestamp——仅用于业务
     * 明确需要重盖事件身份的场景。</p>
     */
    protected final void fillDefaults() {
        this.eventId = java.util.UUID.randomUUID().toString().replace("-", "");
        this.timestamp = LocalDateTime.now();
        this.tenantId = TenantContext.getTenantId();
        this.userId = UserContext.getUserId();
        this.traceId = TraceContext.getTraceId();
        this.eventType = DomainEventRegistry.resolveEventType(getClass());
        this.eventVersion = DomainEventRegistry.resolveEventVersion(getClass());
    }
}
