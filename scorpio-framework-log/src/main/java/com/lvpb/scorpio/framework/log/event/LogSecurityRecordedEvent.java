package com.lvpb.scorpio.framework.log.event;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import com.lvpb.scorpio.framework.log.constant.LogConstants;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 安全日志可靠事件（安全事件追溯不丢，RELIABLE 缺省档）。
 *
 * <p><b>消费者</b>：{@code LogStoreEventListener} → {@code LogStore#saveSecurity}；
 * <b>来源</b>：{@code LogService.recordSecurity}。{@code reason} 只记元数据，不记攻击载荷。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType(LogConstants.EVENT_TYPE_PREFIX + "security")
@DomainEventVersion(1)
public class LogSecurityRecordedEvent extends DomainEvent {

    /**
     * 无参构造（Jackson 反序列化契约——mq 注册表预检面）。
     */
    public LogSecurityRecordedEvent() {
    }

    /**
     * 业务构造。
     *
     * @param entry 安全日志条目
     */
    public LogSecurityRecordedEvent(SecurityLogEntry entry) {
        this.entry = entry;
        setSource("scorpio-log");
    }

    /**
     * 安全日志条目（哈希链首期关闭——prevHash/entryHash 预留位恒 null）
     */
    private SecurityLogEntry entry;
}
