package com.lvpb.scorpio.framework.open.policy;

import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.api.listener.StatusListener;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 开放动态策略快照（28 号 Q3——policy 三通道模式复刻轻量版）
 *
 * <p><b>三通道</b>（26 号 policy 三通道同款）：Store 变更（refresh）→ RTopic
 * 广播他实例（通道 scorpio:open:policy:refresh，sourceId 自过滤）→ 定时校准
 * 兜底。宽松重载（非法行 WARN 跳过）；严格启动（fail-fast）。</p>
 *
 * <p><b>backlog 备案</b>（28 号 Q3）：policy 与 open 两套"策略快照+广播刷新"——
 * 将来提炼为通用设施共用。</p>
 *
 * @author lvpb
 */
@Slf4j
public class OpenPolicySnapshot {

    /**
     * 刷新广播通道
     */
    public static final String REFRESH_CHANNEL = "scorpio:open:policy:refresh";

    private final @Nullable OpenApiPolicyStore store;
    private final Duration refreshInterval;
    private final @Nullable RTopic topic;
    private final @Nullable Integer listenerId;
    private final String sourceId;
    private final AtomicReference<List<OpenPolicyOverride>> overrides =
            new AtomicReference<>(List.of());
    private volatile @Nullable ScheduledExecutorService scheduler;

    /**
     * 构造注入（Redisson 可空——缺席单实例模式：手动 refresh+校准）。
     *
     * @param storeProvider    Store SPI Provider（可空——纯静态形态恒空集）
     * @param redissonProvider Redisson Provider（可空——广播降级）
     * @param refreshInterval  校准间隔（非正数关闭）
     */
    public OpenPolicySnapshot(ObjectProvider<OpenApiPolicyStore> storeProvider,
                              ObjectProvider<RedissonClient> redissonProvider,
                              Duration refreshInterval) {
        this.store = storeProvider.getIfAvailable();
        this.refreshInterval = refreshInterval;
        this.sourceId = UUID.randomUUID().toString();
        RTopic created = null;
        Integer registered = null;
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (ObjectUtil.isNotNull(redisson) && ObjectUtil.isNotNull(store)) {
            try {
                created = redisson.getTopic(REFRESH_CHANNEL, StringCodec.INSTANCE);
                registered = created.addListener(String.class, (channel, message) -> {
                    if (!sourceId.equals(message)) {
                        reloadQuietly("广播");
                    }
                });
            } catch (Exception e) {
                log.warn("[scorpio][open] 动态策略广播订阅失败（降级校准兜底）: {}", e.getMessage());
            }
        }
        this.topic = created;
        this.listenerId = registered;
    }

    /**
     * 当前快照（不可变）。
     *
     * @return 全量覆盖行（无 Store 恒空集）
     */
    public List<OpenPolicyOverride> current() {
        return overrides.get();
    }

    /**
     * 严格启动加载（装配期——Store 数据非法 fail-fast）。
     */
    public void reloadStrict() {
        if (ObjectUtil.isNull(store)) {
            return;
        }
        List<OpenPolicyOverride> loaded = store.listOverrides();
        for (OpenPolicyOverride override : loaded) {
            if (StrUtil.isBlank(override.path())) {
                throw new IllegalStateException("开放动态策略行非法（path 空）——启动 fail-fast");
            }
        }
        overrides.set(List.copyOf(loaded));
    }

    /**
     * 宽松重载（永不抛——广播/校准/手动共用；非法行跳过）。
     *
     * @param trigger 触发源描述
     */
    public void reloadQuietly(String trigger) {
        if (ObjectUtil.isNull(store)) {
            return;
        }
        try {
            List<OpenPolicyOverride> loaded = store.listOverrides();
            List<OpenPolicyOverride> valid = loaded.stream()
                    .filter(override -> ObjectUtil.isNotNull(override) && StrUtil.isNotBlank(override.path()))
                    .toList();
            overrides.set(valid);
            log.info("[scorpio][open] 动态策略已重载（trigger: {} | 覆盖行: {} 条）", trigger, valid.size());
        } catch (Exception e) {
            log.error("[scorpio][open] 动态策略重载失败保留旧快照（trigger: {}）: {}", trigger, e.getMessage());
        }
    }

    /**
     * 变更刷新入口（Store markChanged 覆写转发至此——本实例重载+广播他实例）。
     */
    public void refresh() {
        reloadQuietly("手动");
        RTopic current = topic;
        if (ObjectUtil.isNotNull(current)) {
            try {
                current.publish(sourceId);
            } catch (Exception e) {
                log.warn("[scorpio][open] 策略广播失败（他实例最坏延迟至校准）: {}", e.getMessage());
            }
        }
    }

    /**
     * 启动定时校准（装配期调用；幂等）。
     */
    public void startCalibration() {
        long intervalMillis = refreshInterval.toMillis();
        if (intervalMillis <= 0 || ObjectUtil.isNotNull(scheduler)) {
            return;
        }
        synchronized (this) {
            if (ObjectUtil.isNotNull(scheduler)) {
                return;
            }
            ScheduledExecutorService created = Executors.newSingleThreadScheduledExecutor(
                    ThreadFactoryBuilder.create().setNamePrefix("scorpio-open-policy-refresh")
                            .setDaemon(true).build());
            created.scheduleWithFixedDelay(() -> reloadQuietly("定时校准"),
                    intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
            this.scheduler = created;
        }
    }

    /**
     * 生命周期收尾（Spring 推断式 destroy）。
     */
    public void close() {
        ScheduledExecutorService current = scheduler;
        scheduler = null;
        if (ObjectUtil.isNotNull(current)) {
            current.shutdownNow();
        }
        if (ObjectUtil.isNotNull(topic) && ObjectUtil.isNotNull(listenerId)) {
            try {
                topic.removeListener(listenerId);
            } catch (Exception e) {
                // 退订失败由 Redisson 自动清理
            }
        }
    }
}
