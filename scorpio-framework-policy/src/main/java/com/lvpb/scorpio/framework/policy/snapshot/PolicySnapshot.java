package com.lvpb.scorpio.framework.policy.snapshot;

import cn.hutool.core.thread.ThreadFactoryBuilder;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.policy.config.ScorpioPolicyProperties;
import com.lvpb.scorpio.framework.policy.model.PolicyOverride;
import com.lvpb.scorpio.framework.policy.model.PolicyStore;
import com.lvpb.scorpio.framework.policy.resolve.PolicyOverrideValidator;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 策略内存快照（26 号 Q3——AtomicReference 全量快照 + 三通道刷新）
 *
 * <p><b>形态</b>：启动全量加载 → Store 变更（{@code refresh}）→ RTopic 跨实例
 * 广播（{@code RedissonPolicyBroadcaster}，无 Redis=单实例手动/校准）→
 * 定时校准兜底（cache 三通道样板——一切刷新链的最终防线，forge 坑④⑥⑰免疫）。
 * Filter 热路径只读 {@link #current()}（不可变列表零拷贝引用——解析不查 Store，
 * 坑⑤"一次登录 4~6 条策略 SQL"免疫）。</p>
 *
 * <p><b>双模校验</b>：</p>
 * <ul>
 *   <li><b>启动严格</b>（{@link #reloadStrict()}）：数据非法行 → 启动失败
 *       （26 号"启动期暴露非法数据"兜底）；Store 查询异常 → fail-open 空快照
 *       （底座暂不可用可自愈，默认 AUTH=ENABLE 安全向）</li>
 *   <li><b>运行宽松</b>（{@link #reloadQuietly(String)}）：非法行 WARN 跳过
 *       其余照常（不炸运行实例）；查询异常保留旧快照继续服务</li>
 * </ul>
 *
 * <p><b>线程安全</b>：AtomicReference 整体替换（读无锁、写竞态末次胜——
 * 重载均幂等，良性竞态）。定时校准任务永不抛（未捕获异常会取消周期任务，
 * 全体 try/catch 兜住）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class PolicySnapshot {

    private final @Nullable PolicyStore store;
    private final ObjectProvider<PolicyRefreshBroadcaster> broadcasterProvider;
    private final ScorpioPolicyProperties properties;

    /**
     * 全量覆盖行快照（不可变——整体替换）
     */
    private final AtomicReference<List<PolicyOverride>> overrides =
            new AtomicReference<>(List.of());

    /**
     * 定时校准执行器（interval 非正数时永不创建——校准关闭）
     */
    private volatile @Nullable ScheduledExecutorService scheduler;

    /**
     * 构造注入。
     *
     * @param store              Store SPI（可空——无 DB 部署全默认）
     * @param broadcasterProvider 广播器 Provider（可空解析——Redis 缺席时 NO_OP 语义，
     *                            延迟解析打断 snapshot↔broadcaster 构造环）
     * @param properties         配置面（校准间隔）
     */
    public PolicySnapshot(@Nullable PolicyStore store,
                          @NonNull ObjectProvider<PolicyRefreshBroadcaster> broadcasterProvider,
                          @NonNull ScorpioPolicyProperties properties) {
        this.store = store;
        this.broadcasterProvider = broadcasterProvider;
        this.properties = properties;
    }

    /**
     * 启动初始加载（严格模式——AutoConfiguration 装配期调用）。
     *
     * <p>数据非法行抛 {@link IllegalStateException}（启动 fail-fast——策略配置
     * 错误必须修）；Store 查询异常 fail-open 记 ERROR 保持旧快照（底座暂不可用
     * 可自愈——定时校准重试，默认 AUTH=ENABLE 安全向）。</p>
     */
    public void reloadStrict() {
        List<PolicyOverride> loaded;
        try {
            loaded = loadRows();
        } catch (Exception e) {
            log.error("[scorpio][policy] 启动加载查询失败保留当前快照（等定时校准自愈）: {}", e.getMessage(), e);
            return;
        }
        List<PolicyOverride> valid = new ArrayList<>(loaded.size());
        for (PolicyOverride override : loaded) {
            try {
                PolicyOverrideValidator.validate(override);
                valid.add(override);
            } catch (Exception e) {
                throw new IllegalStateException("策略覆盖行校验失败（启动 fail-fast——拒绝带非法策略数据上线）: "
                        + "path=" + (ObjectUtil.isNull(override) ? "null 行" : override.path())
                        + " -> " + e.getMessage(), e);
            }
        }
        overrides.set(List.copyOf(valid));
    }

    /**
     * 宽松重载（永不抛——广播接收/定时校准/手动刷新共用）。
     *
     * <p>非法行 WARN 跳过其余照常；Store 查询异常保留旧快照。</p>
     *
     * @param trigger 触发源描述（日志观测用）
     */
    public void reloadQuietly(String trigger) {
        try {
            List<PolicyOverride> loaded = loadRows();
            List<PolicyOverride> valid = new ArrayList<>(loaded.size());
            for (PolicyOverride override : loaded) {
                if (ObjectUtil.isNull(override)) {
                    log.warn("[scorpio][policy] 覆盖行集含 null 元素已跳过（trigger: {} | Store 实现缺陷）", trigger);
                    continue;
                }
                try {
                    PolicyOverrideValidator.validate(override);
                    valid.add(override);
                } catch (Exception e) {
                    log.warn("[scorpio][policy] 覆盖行非法已跳过（trigger: {} | path: {} | 原因: {}）",
                            trigger, override.path(), e.getMessage());
                }
            }
            List<PolicyOverride> next = List.copyOf(valid);
            List<PolicyOverride> prev = overrides.getAndSet(next);
            if (next.size() != prev.size()) {
                log.info("[scorpio][policy] 快照已重载（trigger: {} | 覆盖行: {} → {} 条）",
                        trigger, prev.size(), next.size());
            }
        } catch (Exception e) {
            // 保留旧快照继续服务（fail-open——校准链永不因底座抖动中断）
            log.error("[scorpio][policy] 快照重载失败保留旧数据（trigger: {}）: {}", trigger, e.getMessage(), e);
        }
    }

    /**
     * 变更刷新入口（Store 变更接线调用——完整刷新链）。
     *
     * <p>本实例重载 + 广播他实例（收到方各自重载）；广播失败不阻塞本地
     * （fail-open——他实例最坏延迟至定时校准）。</p>
     *
     * @param description 变更描述（可空——广播日志观测用）
     */
    public void refresh(@Nullable String description) {
        reloadQuietly(ObjectUtil.isNull(description) ? "手动刷新" : description);
        PolicyRefreshBroadcaster broadcaster = broadcasterProvider.getIfAvailable();
        if (ObjectUtil.isNotNull(broadcaster)) {
            broadcaster.broadcast(description);
        }
        log.info("[scorpio][policy] 策略已刷新（trigger: {} | 覆盖行: {} 条）",
                ObjectUtil.isNull(description) ? "手动刷新" : description, overrides.get().size());
    }

    /**
     * 当前快照（不可变——Filter 热路径只读，零拷贝）。
     *
     * @return 全量覆盖行集（无 Store 部署恒空集）
     */
    public List<PolicyOverride> current() {
        return overrides.get();
    }

    /**
     * 启动定时校准（interval 非正数=关闭——幂等可重入）。
     */
    public void startCalibration() {
        long intervalSeconds = properties.getRefreshInterval().toSeconds();
        if (intervalSeconds <= 0 || ObjectUtil.isNotNull(scheduler)) {
            return;
        }
        synchronized (this) {
            if (ObjectUtil.isNotNull(scheduler)) {
                return;
            }
            ScheduledExecutorService created = Executors.newSingleThreadScheduledExecutor(
                    ThreadFactoryBuilder.create()
                            .setNamePrefix("scorpio-policy-refresh")
                            .setDaemon(true)
                            .build());
            created.scheduleWithFixedDelay(
                    () -> reloadQuietly("定时校准"),
                    intervalSeconds, intervalSeconds, TimeUnit.SECONDS);
            this.scheduler = created;
        }
    }

    /**
     * 生命周期收尾（Spring @Bean 推断式 destroy——停校准线程并置空，已关闭态显式）。
     */
    public void close() {
        synchronized (this) {
            ScheduledExecutorService current = scheduler;
            scheduler = null;
            if (ObjectUtil.isNotNull(current)) {
                current.shutdownNow();
            }
        }
    }

    private List<PolicyOverride> loadRows() {
        if (ObjectUtil.isNull(store)) {
            return List.of();
        }
        List<PolicyOverride> loaded = store.listOverrides();
        return ObjectUtil.isNull(loaded) ? List.of() : loaded;
    }
}
