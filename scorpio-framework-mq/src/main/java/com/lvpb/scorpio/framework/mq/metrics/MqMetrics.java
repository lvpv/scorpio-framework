package com.lvpb.scorpio.framework.mq.metrics;

/**
 * 可选计数。容器里没有 MeterRegistry 时使用 {@link #NOOP}，不为此增加依赖。
 *
 * @author lvpb
 * @since 2026-12-16
 */
@FunctionalInterface
public interface MqMetrics {

    /**
     * 什么都不记。
     */
    MqMetrics NOOP = name -> {
    };

    /**
     * 指定计数加一。
     *
     * @param name 计数名
     */
    void increment(String name);
}
