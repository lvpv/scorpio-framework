package com.lvpb.scorpio.framework.log.delivery;

import com.lvpb.scorpio.framework.log.annotation.LogDeliveryMode;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.model.LoginLogEntry;
import com.lvpb.scorpio.framework.log.model.OperationLogEntry;
import com.lvpb.scorpio.framework.log.model.SecurityLogEntry;
import com.lvpb.scorpio.framework.log.spi.LogStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.SmartLifecycle;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 异步批量投递器（ASYNC 缺省档：有界队列+批量写入）。
 *
 * <p><b>四要素</b>：有界队列（缺省 10000）
 * + 批量（缺省 200）+ 间隔（缺省 1s）+ <b>队列满降级同步直写</b>
 * （不静默丢——降级计数 + warn 采样：首条与每百条，风暴期不刷屏）。</p>
 *
 * <p><b>停机排空</b>：{@link SmartLifecycle} stop 先中断工作线程再
 * 残余排空 flush（优雅停机——关闭窗口日志不丢）。<b>批失败语义</b>：
 * 存储抖动时整批记错误并计入丢弃（可靠投递不走这条路径）。后台线程不能退出（退出即
 * 全量静默丢，比丢批更糟）。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class AsyncBatchDelivery implements LogDelivery, SmartLifecycle {

    /**
     * 队列任务包装（三选一——类型安全不装箱 Object）
     *
     * @author lvpb
     * @since 2026-12-02
     */
    private record LogTask(OperationLogEntry operation, LoginLogEntry login, SecurityLogEntry security) {

        static LogTask of(OperationLogEntry entry) {
            return new LogTask(entry, null, null);
        }

        static LogTask of(LoginLogEntry entry) {
            return new LogTask(null, entry, null);
        }

        static LogTask of(SecurityLogEntry entry) {
            return new LogTask(null, null, entry);
        }
    }

    private final LogStore store;
    private final ScorpioLogProperties properties;
    private final BlockingQueue<LogTask> queue;
    private final AtomicLong degradedCount = new AtomicLong();
    private final AtomicLong droppedBatchCount = new AtomicLong();
    private volatile boolean running = false;
    private Thread worker;

    /**
     * 构造注入。
     *
     * @param store      存储实现（装配层保证在场）
     * @param properties 配置面（async 段队列参数）
     */
    public AsyncBatchDelivery(LogStore store, ScorpioLogProperties properties) {
        this.store = store;
        this.properties = properties;
        this.queue = new ArrayBlockingQueue<>(properties.getAsync().getQueueCapacity());
    }

    /**
     * 返回模式。
     *
     * @return 结果
     */
    @Override
    public LogDeliveryMode mode() {
        return LogDeliveryMode.ASYNC;
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(OperationLogEntry entry) {
        offerOrDegrade(LogTask.of(entry), () -> store.saveOperation(entry));
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(LoginLogEntry entry) {
        offerOrDegrade(LogTask.of(entry), () -> store.saveLogin(entry));
    }

    /**
     * 投递一条领域事件或日志。
     *
     * @param entry 条目
     */
    @Override
    public void deliver(SecurityLogEntry entry) {
        offerOrDegrade(LogTask.of(entry), () -> store.saveSecurity(entry));
    }

    /**
     * 入队或降级（停机后 offer 仍会成功但无人消费——日志静默滞留
     * 与"关闭窗口日志不丢"声明相悖；非 running 状态直接同步直写）。
     */
    private void offerOrDegrade(LogTask task, Runnable directWrite) {
        if (running && queue.offer(task)) {
            return;
        }
        if (!running) {
            // 停机窗口：队列已无人消费——同步直写不丢
            directWrite.run();
            return;
        }
        warnDegraded();
        directWrite.run();
    }

    /**
     * 队列满降级采样告警（首条+每百条——风暴期不刷屏；计数随时可读供自知）。
     */
    private void warnDegraded() {
        long count = degradedCount.incrementAndGet();
        if (count == 1 || count % 100 == 0) {
            log.warn("[scorpio][log] 异步队列已满（容量 {}），本条降级同步直写——累计降级 {} 次",
                    properties.getAsync().getQueueCapacity(), count);
        }
    }

    /**
     * 按生命周期启动。
     */
    @Override
    public void start() {
        if (running) {
            return;
        }
        worker = new Thread(this::drainLoop, "scorpio-log-async");
        worker.setDaemon(true);
        worker.start();
        running = true;
        log.info("[scorpio][log] 异步批量投递已启动（队列 {} / 批量 {} / 间隔 {}ms）",
                properties.getAsync().getQueueCapacity(),
                properties.getAsync().getBatchSize(),
                properties.getAsync().getFlushInterval().toMillis());
    }

    /**
     * 按生命周期停止。
     */
    @Override
    public void stop() {
        if (!running) {
            return;
        }
        running = false;
        if (Objects.nonNull((worker))) {
            worker.interrupt();
            try {
                worker.join(TimeUnit.SECONDS.toMillis(10));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        drainRemainder();
        log.info("[scorpio][log] 异步批量投递已停止（残余排空完成——降级 {} 次 / 丢批 {} 次）",
                degradedCount.get(), droppedBatchCount.get());
    }

    /**
     * 当前是否处于运行中。
     *
     * @return 是否满足
     */
    @Override
    public boolean isRunning() {
        return running;
    }

    /**
     * 后台循环（poll 攒头 + drainTo 攒批 + flush；中断退环前 flush 手里
     * 半批——interrupt 打断 poll 与 flush 之间窗口的防丢修复）。
     */
    private void drainLoop() {
        int batchSize = properties.getAsync().getBatchSize();
        long flushMillis = properties.getAsync().getFlushInterval().toMillis();
        List<LogTask> batch = new ArrayList<>(batchSize);
        while (running) {
            try {
                LogTask head = queue.poll(flushMillis, TimeUnit.MILLISECONDS);
                if (Objects.isNull((head))) {
                    continue;
                }
                batch.add(head);
                queue.drainTo(batch, batchSize - 1);
                flush(batch);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                flush(batch);
                break;
            } catch (Exception e) {
                // flush 内部已自吞——此处兜底防未知异常杀死循环；手里批同样兜底 flush
                flush(batch);
                log.error("[scorpio][log] 异步投递循环异常（循环继续）", e);
            }
        }
    }

    /**
     * 停机残余排空（stop 后队列可能仍有任务——drainTo 返回 0 即排尽）。
     */
    private void drainRemainder() {
        List<LogTask> batch = new ArrayList<>(properties.getAsync().getBatchSize());
        while (queue.drainTo(batch, properties.getAsync().getBatchSize()) > 0) {
            flush(batch);
        }
    }

    /**
     * 批量落库（分类：操作日志 saveBatch / 登录安全逐条——量小不批）。
     */
    private void flush(List<LogTask> batch) {
        if (batch.isEmpty()) {
            return;
        }
        try {
            List<OperationLogEntry> operations = null;
            for (LogTask task : batch) {
                if ((Objects.nonNull(task.operation()))) {
                    if (Objects.isNull((operations))) {
                        operations = new ArrayList<>();
                    }
                    operations.add(task.operation());
                } else if ((Objects.nonNull(task.login()))) {
                    store.saveLogin(task.login());
                } else if ((Objects.nonNull(task.security()))) {
                    store.saveSecurity(task.security());
                }
            }
            if (Objects.nonNull((operations))) {
                store.saveBatch(operations);
            }
        } catch (Exception e) {
            long count = droppedBatchCount.incrementAndGet();
            log.error("[scorpio][log] 异步批量落库失败——整批 {} 条丢弃（累计丢批 {} 次；可靠性需求请用 RELIABLE 档）",
                    batch.size(), count, e);
        } finally {
            batch.clear();
        }
    }

    /**
     * 降级次数（自知面——装配层自知日志读取）。
     *
     * @return 队列满降级同步直写的累计次数
     */
    public long getDegradedCount() {
        return degradedCount.get();
    }

    /**
     * 丢批次数（自知面）。
     *
     * @return Store 失败整批丢弃的累计次数
     */
    public long getDroppedBatchCount() {
        return droppedBatchCount.get();
    }

    /**
     * 当前队列水位（自知面）。
     *
     * @return 队列中待落库任务数
     */
    public int getQueueSize() {
        return queue.size();
    }
}
