package com.lvpb.scorpio.framework.websocket.observe;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * 进程内分项计数。不把「方法没抛异常」记成送达。
 * Micrometer 在场时通过 {@link #bind(Consumer)} 同步打点，不硬依赖 micrometer 类。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class WebsocketMetrics {

    private final AtomicLong accepted = new AtomicLong();
    private final AtomicLong routedLocal = new AtomicLong();
    private final AtomicLong published = new AtomicLong();
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicLong slowClosed = new AtomicLong();
    private final AtomicLong undelivered = new AtomicLong();
    private final AtomicLong discardedAck = new AtomicLong();

    private volatile Consumer<String> meterHook = name -> {
    };

    /**
     * 绑定外部计数器（Micrometer bridge）。name 为 metric 后缀。
     *
     * @param hook 钩子；null 表示清空
     */
    public void bind(Consumer<String> hook) {
        this.meterHook = Objects.isNull(hook) ? name -> {
        } : hook;
    }

    /** Push 已通过类型校验并交给执行器。 */
    public void accepted() {
        accepted.incrementAndGet();
        meterHook.accept("accepted");
    }

    /** 本地 send 一次。 */
    public void routedLocal() {
        routedLocal.incrementAndGet();
        meterHook.accept("routedLocal");
    }

    /** 跨节点发布成功一次。 */
    public void published() {
        published.incrementAndGet();
        meterHook.accept("published");
    }

    /** 执行器队列满，任务没有进入执行器。 */
    public void dropped() {
        dropped.incrementAndGet();
        meterHook.accept("dropped");
    }

    /** 慢客户端被关闭。 */
    public void slowClosed() {
        slowClosed.incrementAndGet();
        meterHook.accept("slowClosed");
    }

    /**
     * 定向会话在本节点不存在，且索引也没有可投节点 / 节点发布失败。
     */
    public void undelivered() {
        undelivered.incrementAndGet();
        meterHook.accept("undelivered");
    }

    /** 已认证会话的 ACK 被丢弃。 */
    public void discardedAck() {
        discardedAck.incrementAndGet();
        meterHook.accept("discardedAck");
    }

    /**
     * 返回accepted次数。
     *
     * @return 数值
     */
    public long acceptedCount() {
        return accepted.get();
    }

    /**
     * 返回routed本地次数。
     *
     * @return 数值
     */
    public long routedLocalCount() {
        return routedLocal.get();
    }

    /**
     * 返回published次数。
     *
     * @return 数值
     */
    public long publishedCount() {
        return published.get();
    }

    /**
     * 返回dropped次数。
     *
     * @return 数值
     */
    public long droppedCount() {
        return dropped.get();
    }

    /**
     * 返回slowClosed次数。
     *
     * @return 数值
     */
    public long slowClosedCount() {
        return slowClosed.get();
    }

    /**
     * 返回undelivered次数。
     *
     * @return 数值
     */
    public long undeliveredCount() {
        return undelivered.get();
    }

    /**
     * 返回discarded回执次数。
     *
     * @return 数值
     */
    public long discardedAckCount() {
        return discardedAck.get();
    }

    /**
     * 自知日志用的分项文本。
     *
     * @return accepted/routedLocal/published/dropped/slowClosed/undelivered
     */
    public String format() {
        return "accepted=" + accepted.get()
                + " routedLocal=" + routedLocal.get()
                + " published=" + published.get()
                + " dropped=" + dropped.get()
                + " slowClosed=" + slowClosed.get()
                + " undelivered=" + undelivered.get();
    }
}
