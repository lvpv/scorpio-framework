package com.lvpb.scorpio.framework.outbound.audit;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 出站审计事件（mq RELIABLE 发布，scorpio.outbound.audit 分立）。
 *
 * <p><b>红线</b>：URL 只记 path 不记 query；永不记请求体/响应体/
 * Authorization/Cookie/签名头。消费者：业务 system 层订阅落审计表。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType("scorpio.outbound.audit")
@DomainEventVersion(1)
public class OutboundAuditEvent extends DomainEvent {

    /**
     * 无参构造（Jackson 契约）。
     */
    public OutboundAuditEvent() {
    }

    /**
     * 出站审计事件。
     *
     * @param scene 场景
     * @param method 方法
     * @param scheme 协议
     * @param host 主机
     * @param port 端口
     * @param path 路径
     * @param statusCode 状态编码
     * @param result 结果
     * @param failureReason 失败原因
     * @param durationMs 耗时毫秒
     * @param tenantId 租户标识
     * @param occurredAt occurredAt
     */
    public OutboundAuditEvent(String scene, String method, String scheme, String host,
                              Integer port, String path, @Nullable Integer statusCode,
                              String result, @Nullable String failureReason, long durationMs,
                              @Nullable Long tenantId, LocalDateTime occurredAt) {
        this.scene = scene;
        this.method = method;
        this.scheme = scheme;
        this.host = host;
        this.port = port;
        this.path = path;
        this.statusCode = statusCode;
        this.result = result;
        this.failureReason = failureReason;
        this.durationMs = durationMs;
        this.tenantId = tenantId;
        this.occurredAt = occurredAt;
    }

    /**
     * 出站场景
     */
    private String scene;

    /**
     * HTTP 方法
     */
    private String method;

    /**
     * 协议（http/https）
     */
    private String scheme;

    /**
     * 目标主机
     */
    private String host;

    /**
     * 目标端口
     */
    private Integer port;

    /**
     * 请求路径（不含 query——红线）
     */
    private String path;

    /**
     * 响应状态码（拒绝时 null）
     */
    private Integer statusCode;

    /**
     * 结果（SUCCESS/REJECTED/FAILED）
     */
    private String result;

    /**
     * 拒绝原因（业务码或异常类型——红线：非原文非体）
     */
    private String failureReason;

    /**
     * 耗时毫秒
     */
    private long durationMs;

    /**
     * 租户
     */
    private Long tenantId;

    /**
     * 调用时刻
     */
    private LocalDateTime occurredAt;
}
