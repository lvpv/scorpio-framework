package com.lvpb.scorpio.framework.mq.publish;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.event.DomainEvent;
import com.lvpb.scorpio.framework.core.event.EventBus;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.mq.broadcast.EventBroadcaster;
import com.lvpb.scorpio.framework.mq.config.ScorpioMqProperties;
import com.lvpb.scorpio.framework.mq.exception.MqReason;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.mq.outbox.OutboxRecord;
import com.lvpb.scorpio.framework.mq.outbox.OutboxStatus;
import com.lvpb.scorpio.framework.mq.outbox.OutboxStore;
import com.lvpb.scorpio.framework.mq.registry.EventPayloadCodec;
import com.lvpb.scorpio.framework.mq.registry.EventTypeRegistry;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * EventBus 的 Spring 实现（27 号 Q3 语义矩阵的执行体——core 冻结契约的实现方）
 *
 * <p><b>五方法矩阵</b>（Q3 全格冻结）：</p>
 * <ul>
 *   <li><b>publish</b>：有事务注册 afterCommit 提交后发（回滚不发——坑①免疫）；
 *       无事务立即发。afterCommit 内异常记 ERROR 不回传（事务已成功不假报失败）</li>
 *   <li><b>publishReliable / publishDelayed / publishBatch</b>：同事务写账本
 *       （无独立事务时 REQUIRES_NEW 写）；无 Store 运行时防线——抛 core 钉死码
 *       10000005001L、业务事务回滚（Q1 防线 2）</li>
 *   <li><b>publishBroadcast</b>：有事务 afterCommit 后 RTopic；Redis 缺席
 *       本地直发一次+WARN（Q3 降级格）</li>
 * </ul>
 *
 * <p><b>账本组装纪律</b>：类型码校验+序列化+hash+取号全部在发布现场（业务事务
 * 内）完成——序列化失败/超限即抛码回滚，不留"发不出去却已提交"的破洞。</p>
 *
 * @author lvpb
 */
@Slf4j
public class SpringEventBus implements EventBus {

    private final ApplicationEventPublisher eventPublisher;
    private final ObjectProvider<OutboxStore> storeProvider;
    private final ObjectProvider<EventBroadcaster> broadcasterProvider;
    private final EventTypeRegistry registry;
    private final ScorpioMqProperties properties;
    private final TransactionTemplate standaloneTransaction;

    /**
     * 构造注入。
     *
     * @param eventPublisher     Spring 事件发布器（LOCAL 与广播订阅端共用）
     * @param storeProvider      Outbox Store Provider（可空——outbox 未启用/无 mybatis）
     * @param broadcasterProvider 广播器 Provider（可空——Redis 缺席本地降级）
     * @param properties          配置面
     * @param transactionManager  事务管理器（无事务现场的独立落账用）
     */
    public SpringEventBus(ApplicationEventPublisher eventPublisher,
                          ObjectProvider<OutboxStore> storeProvider,
                          ObjectProvider<EventBroadcaster> broadcasterProvider,
                          EventTypeRegistry registry,
                          ScorpioMqProperties properties,
                          @Nullable PlatformTransactionManager transactionManager) {
        this.eventPublisher = eventPublisher;
        this.storeProvider = storeProvider;
        this.broadcasterProvider = broadcasterProvider;
        this.registry = registry;
        this.properties = properties;
        TransactionTemplate template = ObjectUtil.isNotNull(transactionManager)
                ? new TransactionTemplate(transactionManager) : null;
        if (ObjectUtil.isNotNull(template)) {
            template.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
        }
        this.standaloneTransaction = template;
    }

    // ==================== LOCAL ====================

    @Override
    public void publish(DomainEvent event) {
        // 有事务：提交后发（回滚不发）；无事务：立即发（Q3 矩阵）
        afterCommitOrNow(() -> eventPublisher.publishEvent(event));
    }

    // ==================== BROADCAST ====================

    @Override
    public void publishBroadcast(DomainEvent event) {
        EventPayloadCodec.requireEventType(event);
        requireRegistered(event);
        afterCommitOrNow(() -> {
            EventBroadcaster broadcaster = broadcasterProvider.getIfAvailable();
            if (ObjectUtil.isNull(broadcaster)) {
                // Redis 缺席降级：本地直发一次 + WARN（接收方 TTL/校准兜底——Q3）
                log.warn("[scorpio][mq] 广播底座缺席本地直发（{}）", EventPayloadCodec.observeLine(event));
                eventPublisher.publishEvent(event);
                return;
            }
            broadcaster.broadcast(event, event.getEventType(), EventPayloadCodec.serialize(event));
        });
    }

    // ==================== RELIABLE / DELAYED / BATCH ====================

    @Override
    public void publishReliable(DomainEvent event) {
        enqueue(event, LocalDateTime.now());
    }

    @Override
    public void publishDelayed(DomainEvent event, Duration delay) {
        if (ObjectUtil.isNull(delay) || delay.isNegative() || delay.isZero()) {
            throw new FrameworkException(MqReason.EVENT_DELAY_INVALID);
        }
        enqueue(event, LocalDateTime.now().plus(delay));
    }

    @Override
    public void publishBatch(List<? extends DomainEvent> events) {
        // 空批=无事发生（先判空再防线——不因空批炸无 Store 部署）
        if (ObjectUtil.isEmpty(events)) {
            return;
        }
        OutboxStore store = requireStore();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            List<OutboxRecord> records = events.stream().map(event ->
                    buildRecord(store, event, LocalDateTime.now())).toList();
            writeOutbox(store, records);
        } else {
            TransactionTemplate template = resolveStandaloneTransaction();
            if (ObjectUtil.isNull(template)) {
                List<OutboxRecord> records = events.stream().map(event ->
                        buildRecord(store, event, LocalDateTime.now())).toList();
                writeOutbox(store, records);
            } else {
                // P0-6 同源修复：无业务事务时取号+落账同事务原子完成
                template.executeWithoutResult(status -> {
                    List<OutboxRecord> records = events.stream().map(event ->
                            buildRecord(store, event, LocalDateTime.now())).toList();
                    writeOutbox(store, records);
                });
            }
        }
        log.info("[scorpio][mq] 批量可靠事件已落账（{} 条）", events.size());
    }

    // ==================== 内部 ====================

    /**
     * afterCommit 执行期守卫（P0-5 修复）——afterCommit 回调内嵌套 publish 时
     * isSynchronizationActive 仍为 true，若走注册分支新 synchronization 会
     * 永不收到 afterCommit 调用（Spring 同步列表是快照副本遍历，triggerAfterCommit
     * 先于 cleanup 执行）——事件无声蒸发。守卫标记在位时降级同步直发。
     */
    private static final ThreadLocal<Boolean> IN_AFTER_COMMIT = new ThreadLocal<>();

    /**
     * 单条落账（RELIABLE/DELAYED 共用——available_at 承载延迟闹钟）。
     *
     * <p>P0-6 修复：无业务事务现场时，buildRecord（含取号）与 insertBatch
     * 纳入同一独立事务——此前 buildRecord 在 writeOutbox 之前执行，无事务时
     * upsert 自动提交（行锁即释）+ select 无锁快照读，两并发发布者交错
     * 双取同号击穿聚合阻塞防线。有业务事务时保持原样（取号在业务事务内，
     * 行锁持有至提交——原子绑定语义不变）。</p>
     */
    private void enqueue(DomainEvent event, LocalDateTime availableAt) {
        OutboxStore store = requireStore();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            writeOutbox(store, List.of(buildRecord(store, event, availableAt)));
            return;
        }
        TransactionTemplate template = resolveStandaloneTransaction();
        if (ObjectUtil.isNull(template)) {
            // 无事务管理器兑底（非标准部署）：保持原序直写，交由数据源自动提交
            writeOutbox(store, List.of(buildRecord(store, event, availableAt)));
            return;
        }
        template.executeWithoutResult(status ->
                writeOutbox(store, List.of(buildRecord(store, event, availableAt))));
    }

    /**
     * 账本记录组装（发布现场=业务事务内：类型码校验/序列化/hash/取号）。
     */
    private OutboxRecord buildRecord(OutboxStore store, DomainEvent event, LocalDateTime availableAt) {
        EventPayloadCodec.requireEventType(event);
        requireRegistered(event);
        String payload = EventPayloadCodec.serialize(event);
        EventPayloadCodec.checkSize(payload, properties.getOutbox().getPayloadMaxBytes());

        OutboxRecord record = new OutboxRecord();
        // 平台级事件（无租户上下文）记账平台租户——record/取号/Inbox 三处一致兜底
        Long tenantId = ObjectUtil.defaultIfNull(event.getTenantId(),
                com.lvpb.scorpio.framework.core.constant.CommonConstants.PLATFORM_TENANT_ID);
        record.setTenantId(tenantId);
        record.setEventId(event.getEventId());
        record.setEventType(event.getEventType());
        record.setEventVersion(event.getEventVersion());
        record.setSource(event.getSource());
        record.setAggregateType(event.getAggregateType());
        record.setAggregateId(event.getAggregateId());
        if (ObjectUtil.isNotNull(event.getAggregateType()) && ObjectUtil.isNotNull(event.getAggregateId())) {
            // 有聚合才取号（行锁递增——同聚合串行取号，Q5）
            record.setAggregateSequence(store.nextSequence(tenantId,
                    event.getAggregateType(), event.getAggregateId()));
        }
        record.setPayload(payload);
        record.setChecksum(EventPayloadCodec.sha256(payload));
        record.setDeliveryStatus(OutboxStatus.PENDING);
        record.setRetryCount(0);
        record.setAvailableAt(availableAt);
        record.setTraceId(event.getTraceId());
        return record;
    }

    /**
     * 落账（有事务走业务事务原子绑定；无事务独立事务写——Q3 矩阵格）。
     */
    private void writeOutbox(OutboxStore store, List<OutboxRecord> records) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            store.insertBatch(records);
            return;
        }
        if (ObjectUtil.isNull(standaloneTransaction)) {
            // 无事务管理器场景兜底（非标准部署）——直接写，交由数据源自动提交
            store.insertBatch(records);
            return;
        }
        standaloneTransaction.executeWithoutResult(status -> store.insertBatch(records));
    }

    /**
     * 发布期注册校验（早暴露防线）：事件类型未入注册表 = event-packages 漏配——
     * 在发布点抛码（优于投递期毒消息 DEAD：错误暴露从"数秒后调度"提前到"当场"）。
     */
    private void requireRegistered(DomainEvent event) {
        if (ObjectUtil.isNull(registry.resolve(event.getEventType()))) {
            throw new FrameworkException(MqReason.EVENT_TYPE_NOT_REGISTERED);
        }
    }

    /**
     * 运行时防线（Q1 防线 2）：无 Store 的 RELIABLE 一律拒绝——抛 core 钉死码，
     * 业务事务回滚（数据提交了事件承诺没兑现=一致性破洞，宁可失败）。
     */
    private OutboxStore requireStore() {
        OutboxStore store = storeProvider.getIfAvailable();
        if (ObjectUtil.isNull(store)) {
            throw new BusinessException(CoreExceptionCode.EVENT_RELIABLE_NOT_SUPPORTED);
        }
        return store;
    }

    /**
     * 事务时机路由（Q3）：有事务注册 afterCommit（提交后执行，回滚不执行）；
     * 无事务立即执行。afterCommit 内异常吞掉记 ERROR（事务已提交不假报失败）。
     *
     * <p>P0-5 修复：afterCommit 执行期置 ThreadLocal 守卫——嵌套 publish
     * 检测到守卫在位时降级同步直发（事件级联发布是领域事件系统常态，
     * 此前级联事件静默丢失且零日志）；守卫在 finally 中清除保证线程池
     * 复用安全。</p>
     *
     * @param action 实际发布动作（事件经闭包捕获——无参动作）
     */
    private void afterCommitOrNow(Runnable action) {
        if (Boolean.TRUE.equals(IN_AFTER_COMMIT.get())) {
            // 嵌套发布（afterCommit 回调内）——同步直发防静默丢失
            action.run();
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        IN_AFTER_COMMIT.set(Boolean.TRUE);
                        action.run();
                    } catch (Exception e) {
                        // 尽力而为语义：事务已成功，不向调用方传播二次异常
                        log.error("[scorpio][mq] 提交后发布失败（事务已提交不回滚）: {}", e.getMessage(), e);
                    } finally {
                        IN_AFTER_COMMIT.remove();
                    }
                }
            });
            return;
        }
        action.run();
    }

    /**
     * 独立事务模板解析（无业务事务现场的原子落账——REQUIRES_NEW）。
     *
     * @return 模板（null=无事务管理器部署）
     */
    private @Nullable TransactionTemplate resolveStandaloneTransaction() {
        return standaloneTransaction;
    }
}
