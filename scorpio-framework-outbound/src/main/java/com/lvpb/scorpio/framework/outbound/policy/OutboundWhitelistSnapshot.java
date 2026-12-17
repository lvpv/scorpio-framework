package com.lvpb.scorpio.framework.outbound.policy;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import com.lvpb.scorpio.framework.outbound.scene.OutboundScene;
import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.redisson.api.RTopic;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 出站白名单快照（启动严格加载、变更刷新、广播、定时校准）。
 *
 * <p>匹配范围是 PLATFORM 行，加上当前租户的 TENANT 行。没有租户上下文时只用 PLATFORM。
 * TENANT 行或非 JOB_RPC/FLOW_API 的 allowPrivate 在严格加载时失败。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class OutboundWhitelistSnapshot {

    private final @Nullable OutboundWhitelistStore store;
    /** 广播主题；无 Redisson 时保持 null，避免回退路径链接 RTopic。 */
    private @Nullable Object topic;
    private @Nullable Integer listenerId;
    private final String sourceId;
    private final Duration refreshInterval;
    private final AtomicReference<List<OutboundWhitelistRule>> rules = new AtomicReference<>(List.of());
    private final AtomicReference<List<OutboundSceneControl>> sceneControls = new AtomicReference<>(List.of());
    private volatile @Nullable ScheduledExecutorService scheduler;

    /**
     * 从 Provider 装配（Redisson 可缺席）。
     *
     * @param storeProvider    Store
     * @param redissonProvider Redisson
     * @param refreshInterval  校准间隔
     */
    public OutboundWhitelistSnapshot(ObjectProvider<OutboundWhitelistStore> storeProvider,
                                    ObjectProvider<RedissonClient> redissonProvider,
                                    Duration refreshInterval) {
        this(storeProvider.getIfAvailable(), redissonProvider.getIfAvailable(), refreshInterval);
    }

    /**
     * 直接注入。redisson 为空时不做广播。
     *
     * @param store           策略源，可空
     * @param redisson        Redisson，可空
     * @param refreshInterval 校准间隔
     */
    public OutboundWhitelistSnapshot(@Nullable OutboundWhitelistStore store,
                                    @Nullable Object redisson,
                                    Duration refreshInterval) {
        this.store = store;
        this.refreshInterval = Objects.isNull(refreshInterval) ? Duration.ZERO : refreshInterval;
        this.sourceId = UUID.randomUUID().toString();
        if (Objects.nonNull(redisson)) {
            bindRedisson(redisson);
        }
    }

    /**
     * 订阅广播。仅在 Redisson 实例非空时调用，回退路径不进入。
     *
     * @param redisson RedissonClient
     */
    private void bindRedisson(Object redisson) {
        try {
            RedissonClient client = (RedissonClient) redisson;
            RTopic created = client.getTopic(
                    com.lvpb.scorpio.framework.outbound.constant.OutboundConstants.REFRESH_CHANNEL,
                    StringCodec.INSTANCE);
            this.listenerId = created.addListener(String.class, (channel, message) -> {
                if (!sourceId.equals(message)) {
                    reloadQuietly("广播");
                }
            });
            this.topic = created;
        } catch (Exception ex) {
            log.warn("[scorpio][outbound] 白名单广播订阅失败（降级校准兜底）: {}", ex.getMessage());
        }
    }

    /**
     * 严格启动加载。非法行失败。
     */
    public void reloadStrict() {
        if (Objects.isNull(store)) {
            rules.set(List.of());
            sceneControls.set(List.of());
            return;
        }
        List<OutboundWhitelistRule> loaded = store.listRules();
        List<OutboundWhitelistRule> accepted = new ArrayList<>();
        for (OutboundWhitelistRule rule : loaded) {
            validateRule(rule);
            accepted.add(rule);
        }
        rules.set(List.copyOf(accepted));
        sceneControls.set(List.copyOf(store.listSceneControls()));
        log.info("[scorpio][outbound] 白名单快照加载（规则 {} 条 | 场景开关 {} 条）",
                accepted.size(), sceneControls.get().size());
    }

    /**
     * 宽松重载。非法行跳过，失败保留旧快照。
     *
     * @param trigger 触发源
     */
    public void reloadQuietly(String trigger) {
        if (Objects.isNull(store)) {
            return;
        }
        try {
            List<OutboundWhitelistRule> loaded = store.listRules();
            List<OutboundWhitelistRule> valid = new ArrayList<>();
            for (OutboundWhitelistRule rule : loaded) {
                try {
                    validateRule(rule);
                    valid.add(rule);
                } catch (RuntimeException ex) {
                    log.warn("[scorpio][outbound] 白名单行已跳过: {}", ex.getMessage());
                }
            }
            rules.set(List.copyOf(valid));
            sceneControls.set(List.copyOf(store.listSceneControls()));
        } catch (Exception ex) {
            log.error("[scorpio][outbound] 白名单重载失败保留旧快照（trigger: {}）: {}",
                    trigger, ex.getMessage());
        }
    }

    /**
     * 本机重载并广播。
     */
    public void refresh() {
        reloadQuietly("手动");
        if (Objects.nonNull(topic)) {
            try {
                ((RTopic) topic).publish(sourceId);
            } catch (Exception ex) {
                log.warn("[scorpio][outbound] 白名单广播失败（他实例最坏延迟至校准）: {}", ex.getMessage());
            }
        }
    }

    /**
     * 当前规则。
     *
     * @return 只读快照
     */
    public List<OutboundWhitelistRule> currentRules() {
        return rules.get();
    }

    /**
     * 当前场景开关。
     *
     * @return 只读快照
     */
    public List<OutboundSceneControl> currentSceneControls() {
        return sceneControls.get();
    }

    /**
     * 按场景、协议、host、端口和租户匹配。
     *
     * <p>PLATFORM 行始终可见。TENANT 行仅 {@code tenantId} 相等时可见。
     * {@code tenantId} 为空时不看任何 TENANT 行。</p>
     *
     * @param scene    场景
     * @param protocol 协议
     * @param host     规范化 host
     * @param port     端口
     * @param tenantId 当前租户
     * @return 命中行
     */
    public List<OutboundWhitelistRule> match(String scene, String protocol, String host, int port,
                                            @Nullable Long tenantId) {
        return rules.get().stream()
                .filter(rule -> rule.enabled()
                        && scene.equals(rule.scene())
                        && protocol.equals(rule.protocol())
                        && host.equals(rule.host())
                        && port >= rule.portStart()
                        && port <= rule.portEnd()
                        && visible(rule, tenantId))
                .toList();
    }

    /**
     * 启动校准。间隔非正或已启动则跳过。
     */
    public void startCalibration() {
        long intervalMillis = refreshInterval.toMillis();
        if (intervalMillis <= 0 || Objects.nonNull(scheduler)) {
            return;
        }
        synchronized (this) {
            if (Objects.nonNull(scheduler)) {
                return;
            }
            ScheduledExecutorService created = Executors.newSingleThreadScheduledExecutor(
                    r -> { Thread th = new Thread(r, "scorpio-outbound-whitelist-refresh"); th.setDaemon(true); return th; });
            created.scheduleWithFixedDelay(() -> reloadQuietly("定时校准"),
                    intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
            this.scheduler = created;
        }
    }

    /**
     * 停校准并退订。
     */
    public void close() {
        ScheduledExecutorService current = scheduler;
        scheduler = null;
        if (Objects.nonNull(current)) {
            current.shutdownNow();
        }
        if (Objects.nonNull(topic) && Objects.nonNull(listenerId)) {
            try {
                ((RTopic) topic).removeListener(listenerId);
            } catch (Exception ex) {
                // Redisson 会清理
            }
        }
    }

    private static boolean visible(OutboundWhitelistRule rule, @Nullable Long tenantId) {
        if (OutboundWhitelistRule.SCOPE_PLATFORM.equals(rule.scopeType())) {
            return true;
        }
        if (OutboundWhitelistRule.SCOPE_TENANT.equals(rule.scopeType())) {
            return Objects.nonNull(tenantId) && tenantId.equals(rule.tenantId());
        }
        return false;
    }

    private static void validateRule(OutboundWhitelistRule rule) {
        if (Objects.isNull(rule) || (!StringUtils.hasText(rule.scene())) || (!StringUtils.hasText(rule.host()))
                || (!StringUtils.hasText(rule.protocol()))) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID, "出站白名单行缺少 scene/host/protocol");
        }
        if (!"http".equals(rule.protocol()) && !"https".equals(rule.protocol())) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID,
                    "协议仅支持 http/https: " + rule.protocol());
        }
        if (!OutboundWhitelistRule.SCOPE_PLATFORM.equals(rule.scopeType())
                && !OutboundWhitelistRule.SCOPE_TENANT.equals(rule.scopeType())) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID,
                    "scopeType 非法: " + rule.scopeType());
        }
        if (OutboundWhitelistRule.SCOPE_TENANT.equals(rule.scopeType()) && Objects.isNull(rule.tenantId())) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID, "TENANT 规则缺少 tenantId");
        }
        if (rule.portStart() < 1 || rule.portEnd() < rule.portStart() || rule.portEnd() > 65535) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID, "端口非法: " + rule.host());
        }
        String canonical;
        try {
            canonical = OutboundUrlNormalizer.canonicalHost(rule.host());
        } catch (FrameworkException ex) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID,
                    "host 无法规范化: " + rule.host(), ex);
        }
        if (!canonical.equals(rule.host())) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID,
                    "host 必须是规范化精确值: " + rule.host());
        }
        if (rule.allowPrivate() && (!OutboundWhitelistRule.SCOPE_PLATFORM.equals(rule.scopeType())
                || !builtinPrivateScene(rule.scene()))) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RULE_INVALID,
                    "私网仅 PLATFORM 规则可给 JOB_RPC/FLOW_API 放行: " + rule.scene());
        }
    }

    private static boolean builtinPrivateScene(String scene) {
        return OutboundScene.JOB_RPC.scene().equals(scene) || OutboundScene.FLOW_API.scene().equals(scene);
    }
}
