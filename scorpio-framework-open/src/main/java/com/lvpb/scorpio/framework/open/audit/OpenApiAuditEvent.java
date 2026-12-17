package com.lvpb.scorpio.framework.open.audit;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 开放调用审计事件（RELIABLE 发布，审计即证据不丢）
 *
 * <p><b>消费者</b>：业务 system 层 @EventListener 落审计表（建表/索引/查询
 * 全归业务）；<b>红线</b>：只含元数据永不含 payload。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType("scorpio.open.audit")
@DomainEventVersion(1)
public class OpenApiAuditEvent extends DomainEvent {

    /**
     * 无参构造（Jackson 反序列化契约——mq 注册表预检面）。
     */
    public OpenApiAuditEvent() {
    }

    /**
     * 创建实例。
     *
     * @param appId 应用标识
     * @param result 结果
     * @param reason 原因
     * @param path 路径
     * @param method 方法
     * @param latencyMillis 耗时毫秒
     * @param occurredAt 发生时间点
     */
    public OpenApiAuditEvent(@Nullable String appId, String result, @Nullable String reason,
                             @Nullable String path, @Nullable String method, long latencyMillis,
                             LocalDateTime occurredAt) {
        this.appId = appId;
        this.result = result;
        this.reason = reason;
        this.path = path;
        this.method = method;
        this.latencyMillis = latencyMillis;
        this.occurredAt = occurredAt;
    }

    /**
     * 调用方 appId（防线拒绝时可能是探测者——拒绝审计的核心字段）
     */
    private String appId;

    /**
     * 调用结果（SUCCESS/REJECTED/BROKEN）
     */
    private String result;

    /**
     * 拒绝原因（业务码或异常类型——红线：非 payload）
     */
    private String reason;

    /**
     * 请求路径
     */
    private String path;

    /**
     * HTTP 方法
     */
    private String method;

    /**
     * 耗时毫秒
     */
    private long latencyMillis;

    /**
     * 调用时刻
     */
    private LocalDateTime occurredAt;

    /**
     * 客户端 IP（承诺字段——完整补位）
     */
    private String clientIp;
}
