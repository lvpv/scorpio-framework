package com.lvpb.scorpio.framework.log.event;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import com.lvpb.scorpio.framework.log.constant.LogConstants;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 操作日志可靠事件（RELIABLE 档载荷，Outbox 落库可恢复）。
 *
 * <p><b>消费者</b>：{@code LogStoreEventListener} → {@code LogStore#saveOperation}（建表归业务 Store）；
 * <b>红线</b>：Entry 的 payload 三字段（requestParams/responseResult/
 * 快照）已过 LogMasker 脱敏——审计即证据，脱敏后记录行为可审计。</p>
 *
 * <p><b>部署契约</b>：事件类型须在 mq 的 event-packages 扫描注册
 * （未注册发布点抛码——早暴露防线）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType(LogConstants.EVENT_TYPE_PREFIX + "operation")
@DomainEventVersion(1)
public class LogOperationRecordedEvent extends DomainEvent {

    /**
     * 无参构造（Jackson 反序列化契约——mq 注册表预检面）。
     */
    public LogOperationRecordedEvent() {
    }

    /**
     * 业务构造（source 固定 scorpio-log——Outbox 记账来源标识）。
     *
     * @param entry 操作日志条目（已脱敏）
     */
    public LogOperationRecordedEvent(OperationLogEntry entry) {
        this.entry = entry;
        setSource("scorpio-log");
    }

    /**
     * 操作日志条目（脱敏快照语义见模型红线注释）
     */
    private OperationLogEntry entry;
}
