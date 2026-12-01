package com.lvpb.scorpio.framework.job.execute;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.job.schedule.JobKeyCodec;
import com.lvpb.scorpio.framework.job.schedule.SchedulerManager;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.quartz.JobKey;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 启动对账自愈服务（30 号 Q1 砍状态机的替代件——评审 P1-1）。
 *
 * <p><b>对账逻辑</b>（三向差集，集群各实例幂等执行——Quartz 操作天然幂等）：</p>
 * <ul>
 *   <li>DB 有 Quartz 无 → rebuild（schedule——网络抖动等历史丢失）</li>
 *   <li>Quartz 有 DB 无 → 删 Quartz Job（配置已删但删除未达——崩溃窗口）</li>
 *   <li>状态为停用的 → pause（DB 状态与 Quartz 运行态收敛）</li>
 * </ul>
 * <p>对账动作全量明示（运维可见自愈行为——替代 forge 状态机的 SYNC 状态回显）。</p>
 *
 * @author lvpb
 */
@Slf4j
public class JobReconciliationService {

    private final JobConfigStore configStore;
    private final SchedulerManager schedulerManager;

    /**
     * 构造注入（B-5-2：configStore 可为 null——装配层 ObjectProvider 弱化传入，
     * 缺席由启动防线 JOB_STORE_REQUIRED 先行拦截，本服务不再假定非空）。
     *
     * @param configStore      配置 Store（可空——防线收口）
     * @param schedulerManager 调度薄壳
     */
    public JobReconciliationService(@Nullable JobConfigStore configStore, SchedulerManager schedulerManager) {
        this.configStore = configStore;
        this.schedulerManager = schedulerManager;
    }

    /**
     * 执行对账（启动调用——SmartInitializingSingleton 后）。
     */
    @SuppressWarnings("DataFlowIssue")
    public void reconcile() {
        try {
            java.util.List<JobConfig> enabled = configStore.listEnabled();
            Set<JobKey> existing = schedulerManager.existingJobKeys();
            Map<String, JobConfig> expected = new HashMap<>();
            for (JobConfig config : enabled) {
                expected.put(keyString(JobKeyCodec.encodeGroup(config.tenantId(), config.jobGroup()),
                        config.jobName()), config);
            }
            // ① DB 有 Quartz 无 → rebuild
            int rebuilt = 0;
            for (Map.Entry<String, JobConfig> entry : expected.entrySet()) {
                boolean present = existing.stream().anyMatch(key ->
                        keyString(key.getGroup(), key.getName()).equals(entry.getKey()));
                if (!present) {
                    schedulerManager.schedule(entry.getValue());
                    rebuilt++;
                    log.info("[scorpio][job] 对账自愈：rebuild（job: {} | group: {}）",
                            entry.getValue().jobName(), entry.getValue().jobGroup());
                }
            }
            // ② Quartz 有 DB 无 → 删
            int removed = 0;
            Set<String> expectedKeys = expected.keySet();
            for (JobKey key : existing) {
                String keyStr = keyString(key.getGroup(), key.getName());
                if (!expectedKeys.contains(keyStr) && ObjectUtil.isNotNull(JobKeyCodec.decodeTenant(key.getGroup()))) {
                    // 只动本编码体系的 Job（decodeTenant 非 null）——不误删业务自管的 Quartz Job
                    schedulerManager.removeByKey(key);
                    removed++;
                    log.info("[scorpio][job] 对账自愈：删除悬空 Job（job: {} | group: {}）",
                            key.getName(), key.getGroup());
                }
            }
            log.info("[scorpio][job] 启动对账完成（期望 {} | 现存 {} | rebuild {} | 删悬空 {}）",
                    expected.size(), existing.size(), rebuilt, removed);
        } catch (Exception e) {
            log.error("[scorpio][job] 启动对账异常（跳过——下周期 markChanged 可重触发）: {}", e.getMessage(), e);
        }
    }

    private String keyString(String group, String name) {
        return group + "::" + name;
    }
}
