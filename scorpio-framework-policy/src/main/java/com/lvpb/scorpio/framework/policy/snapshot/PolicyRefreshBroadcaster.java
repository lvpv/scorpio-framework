package com.lvpb.scorpio.framework.policy.snapshot;

import org.jspecify.annotations.Nullable;

/**
 * 策略刷新广播器（快照跨实例刷新的广播通道抽象）
 *
 * <p>实现形态：Redis 底座在场时为 RTopic 广播（{@code RedissonPolicyBroadcaster}，
 * 契约通道 {@code scorpio:policy:refresh}——cache 三通道样板）；底座缺席时
 * 装配 {@link #NO_OP}（单实例模式——手动 refresh 与定时校准仍可用）。
 * 接口本身零 Redis 引用——policy 对 cache 为 optional 依赖，广播实现类仅在
 * Redisson 在场时经条件装配加载。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@FunctionalInterface
public interface PolicyRefreshBroadcaster {

    /**
     * 空广播器（单实例模式占位——广播为 no-op，本地重载照常）
     */
    PolicyRefreshBroadcaster NO_OP = description -> {
    };

    /**
     * 广播刷新信号（他实例收到后各自重载 Store 快照；本实例已重载由调用方保证）。
     *
     * @param description 变更描述（可空——仅供广播日志观测）
     */
    void broadcast(@Nullable String description);
}