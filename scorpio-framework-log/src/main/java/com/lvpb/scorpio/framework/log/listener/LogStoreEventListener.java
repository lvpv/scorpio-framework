package com.lvpb.scorpio.framework.log.listener;

import com.lvpb.scorpio.framework.log.event.LogLoginRecordedEvent;
import com.lvpb.scorpio.framework.log.event.LogOperationRecordedEvent;
import com.lvpb.scorpio.framework.log.event.LogSecurityRecordedEvent;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;

/**
 * RELIABLE 档 Outbox 投递后的落库消费者：{@link LogLoginRecordedEvent} /
 * {@link LogOperationRecordedEvent} / {@link LogSecurityRecordedEvent} → {@link LogStore}。
 *
 * <p>SYNC/ASYNC 直写 Store，不发本事件；仅 RELIABLE（Local/Redis/Rocket 投递回本机
 * {@code ApplicationEventPublisher}）走这里。监听失败上抛，便于 Outbox 重试。</p>
 *
 * @author lvpb
 * @since 2026-12-17
 */
@Slf4j
@RequiredArgsConstructor
public class LogStoreEventListener {

    private final LogStore store;

    /**
     * 处理登录。
     *
     * @param event 事件
     */
    @EventListener
    public void onLogin(LogLoginRecordedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getEntry())) {
            log.warn("[scorpio][log] LogLoginRecordedEvent 无 entry，跳过落库");
            return;
        }
        store.saveLogin(event.getEntry());
    }

    /**
     * 处理操作。
     *
     * @param event 事件
     */
    @EventListener
    public void onOperation(LogOperationRecordedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getEntry())) {
            log.warn("[scorpio][log] LogOperationRecordedEvent 无 entry，跳过落库");
            return;
        }
        store.saveOperation(event.getEntry());
    }

    /**
     * 处理安全。
     *
     * @param event 事件
     */
    @EventListener
    public void onSecurity(LogSecurityRecordedEvent event) {
        if (Objects.isNull(event) || Objects.isNull(event.getEntry())) {
            log.warn("[scorpio][log] LogSecurityRecordedEvent 无 entry，跳过落库");
            return;
        }
        store.saveSecurity(event.getEntry());
    }
}
