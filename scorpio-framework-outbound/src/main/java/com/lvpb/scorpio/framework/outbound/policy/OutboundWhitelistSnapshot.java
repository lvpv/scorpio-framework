package com.lvpb.scorpio.framework.outbound.policy;

import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.constant.CommonConstants;
import com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 出站白名单快照（29 号 Q1——三通道：启动严格/变更刷新/RTopic 广播/校准兜底）。
 *
 * <p><b>数据侧红线双层兑现</b>（Q3）：宽松重载对 TENANT+allowPrivate 行 WARN 跳过
 * （不炸运行）；严格启动对全部红线 fail-fast（TENANT 私网/私网场景越权/
 * 端口非法）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class OutboundWhitelistSnapshot {

    private final @Nullable OutboundWhitelistStore store;
    private final @Nullable RTopic topic;
    private final @Nullable Integer listenerId;
    private final String sourceId;
    private final Duration refreshInterval;
    private final AtomicReference<List<OutboundWhitelistRule>> rules =
            new AtomicReference<>(List.of());
    private final AtomicReference<List<OutboundSceneControl>> sceneControls =
            new AtomicReference<>(List.of());
    private volatile @Nullable ScheduledExecutorService scheduler;

    /**
     * 构造注入（含广播订阅——Redisson 可缺席单实例模式）。
     *
     * @param storeProvider   Store Provider（可空——全免管形态）
     * @param redissonProvider Redisson Provider（可空——广播降级校准兜底）
     * @param refreshInterval  校准兜底间隔（非正数关闭）
     */
    public OutboundWhitelistSnapshot(ObjectProvider<OutboundWhitelistStore> storeProvider,
                                    ObjectProvider<RedissonClient> redissonProvider,
                                    Duration refreshInterval) {
        this.store = storeProvider.getIfAvailable();
        this.refreshInterval = refreshInterval;
        this.sourceId = UUID.randomUUID().toString();
        RTopic created = null;
        Integer registered = null;
        RedissonClient redisson = redissonProvider.getIfAvailable();
        if (ObjectUtil.isNotNull(redisson)) {
            try {
                created = redisson.getTopic(
                        com.lvpb.scorpio.framework.outbound.constant.OutboundConstants.REFRESH_CHANNEL,
                        StringCodec.INSTANCE);
                registered = created.addListener(String.class, (channel, message) -> {
                    if (!sourceId.equals(message)) {
                        reloadQuietly("广播");
                    }
                });
            } catch (Exception e) {
                log.warn("[scorpio][outbound] 白名单广播订阅失败（降级校准兜底）: {}", e.getMessage());
            }
        }
        this.topic = created;
        this.listenerId = registered;
    }

    /**
     * 严格启动加载（Q3 红线双层——数据侧 fail-fast）。
     */
    public void reloadStrict() {
        if (ObjectUtil.isNull(store)) {
            return;
        }
        List<OutboundWhitelistRule> loaded = store.listRules();
        for (OutboundWhitelistRule rule : loaded) {
            if (StrUtil.isBlank(rule.host()) || rule.portStart() < 1
                    || rule.portEnd() < rule.portStart() || rule.portEnd() > 65535) {
                throw new IllegalStateException("出站白名单行非法（启动 fail-fast）: " + rule.host());
            }
            // Q3 红线：TENANT 规则不可开私网（数据侧硬拒）
            if (OutboundWhitelistRule.SCOPE_TENANT.equals(rule.scopeType()) && rule.allowPrivate()) {
                throw new IllegalStateException("TENANT 白名单规则不可开启私网（Q3 红线）: "
                        + rule.host());
            }
        }
        rules.set(List.copyOf(loaded));
        sceneControls.set(List.copyOf(store.listSceneControls()));
        log.info("[scorpio][outbound] 白名单快照加载（规则 {} 条 | 场景开关 {} 条）",
                loaded.size(), sceneControls.get().size());
    }

    /**
     * 宽松重载（永不抛——广播/校准共用；红线行 WARN 跳过）。
     *
     * @param trigger 触发源
     */
    public void reloadQuietly(String trigger) {
        if (ObjectUtil.isNull(store)) {
            return;
        }
        try {
            List<OutboundWhitelistRule> loaded = store.listRules();
            List<OutboundWhitelistRule> valid = new ArrayList<>();
            for (OutboundWhitelistRule rule : loaded) {
                if (ObjectUtil.isNull(rule) || StrUtil.isBlank(rule.host())) {
                    continue;
                }
                if (OutboundWhitelistRule.SCOPE_TENANT.equals(rule.scopeType()) && rule.allowPrivate()) {
                    log.warn("[scorpio][outbound] TENANT 私网规则已跳过（Q3 红线）: {}", rule.host());
                    continue;
                }
                valid.add(rule);
            }
            rules.set(valid);
            sceneControls.set(List.copyOf(store.listSceneControls()));
        } catch (Exception e) {
            log.error("[scorpio][outbound] 白名单重载失败保留旧快照（trigger: {}）: {}",
                    trigger, e.getMessage());
        }
    }

    /**
     * 变更刷新入口（Store markChanged 覆写转发——本实例重载+广播他实例）。
     */
    public void refresh() {
        reloadQuietly("手动");
        if (ObjectUtil.isNotNull(topic)) {
            try {
                topic.publish(sourceId);
            } catch (Exception e) {
                log.warn("[scorpio][outbound] 白名单广播失败（他实例最坏延迟至校准）: {}", e.getMessage());
            }
        }
    }

    /**
     * 当前规则快照（管理门面查询面——只读）。
     *
     * @return 全量规则行
     */
    public java.util.List<OutboundWhitelistRule> currentRules() {
        return rules.get();
    }

    /**
     * 当前场景开关快照（管理门面查询面——只读）。
     *
     * @return 全量场景开关行
     */
    public java.util.List<OutboundSceneControl> currentSceneControls() {
        return sceneControls.get();
    }

    /**
     * 白名单行匹配（scene+protocol+host+端口范围——Q3 精确 host 无通配）。
     *
     * @return 命中行集（空=零命中）
     */
    public List<OutboundWhitelistRule> match(String scene, String protocol, String host, int port) {
        return rules.get().stream()
                .filter(rule -> rule.enabled() && rule.scene().equals(scene)
                        && rule.protocol().equals(protocol)
                        && rule.host().equals(host)
                        && port >= rule.portStart() && port <= rule.portEnd())
                .toList();
    }

    /**
     * 场景白名单控制开关（Q1 生效优先级：场景级行 > 全局缺省档）。
     *
     * @param scene       场景码
     * @param defaultMode 全局缺省档（场景行未配置时的缺省）
     * @return true 该场景查白名单
     */
    public boolean sceneWhitelistEnabled(String scene,
                                         ScorpioOutboundProperties.ScenePolicyMode defaultMode) {
        return sceneControls.get().stream()
                .filter(control -> control.scene().equals(scene))
                .findFirst()
                .map(OutboundSceneControl::whitelistEnabled)
                .orElse(defaultMode != ScorpioOutboundProperties.ScenePolicyMode.WHITELIST_OFF);
    }

    /**
     * 存在启用白名单控制的场景（Q1 Store 必需性启动检查的判据）。
     *
     * @return true 任何场景启用（或全局缺省非 WHITELIST_OFF）
     */
    public boolean anySceneControlEnabled(ScorpioOutboundProperties.ScenePolicyMode defaultMode) {
        if (defaultMode != ScorpioOutboundProperties.ScenePolicyMode.WHITELIST_OFF) {
            return true;
        }
        return sceneControls.get().stream().anyMatch(OutboundSceneControl::whitelistEnabled);
    }

    /**
     * 启动校准（幂等）。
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
                    ThreadFactoryBuilder.create().setNamePrefix("scorpio-outbound-whitelist-refresh")
                            .setDaemon(true).build());
            created.scheduleWithFixedDelay(() -> reloadQuietly("定时校准"),
                    intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
            this.scheduler = created;
        }
    }

    /**
     * 生命周期收尾。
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
