package com.lvpb.scorpio.framework.log.event;

import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.DomainEventType;
import com.lvpb.scorpio.framework.core.event.DomainEventVersion;
import com.lvpb.scorpio.framework.log.constant.LogConstants;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 登录日志可靠事件（RELIABLE 缺省档，等保登录轨迹不丢）。
 *
 * <p><b>消费者</b>：{@code LogStoreEventListener} → {@code LogStore#saveLogin}；
 * <b>来源</b>：AuthEventListener 四事件（LOGIN/LOGIN_FAILED/LOGOUT/
 * KICKOUT）+ LogService 编程式面（仅 RELIABLE 档）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@EqualsAndHashCode(callSuper = true)
@Data
@DomainEventType(LogConstants.EVENT_TYPE_PREFIX + "login")
@DomainEventVersion(1)
public class LogLoginRecordedEvent extends DomainEvent {

    /**
     * 无参构造（Jackson 反序列化契约——mq 注册表预检面）。
     */
    public LogLoginRecordedEvent() {
    }

    /**
     * 业务构造。
     *
     * @param entry 登录日志条目
     */
    public LogLoginRecordedEvent(LoginLogEntry entry) {
        this.entry = entry;
        setSource("scorpio-log");
    }

    /**
     * 登录日志条目
     */
    private LoginLogEntry entry;
}
