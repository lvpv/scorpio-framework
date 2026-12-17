package com.lvpb.scorpio.framework.job.execute;

import com.lvpb.scorpio.framework.job.config.JobProfile;
import com.lvpb.scorpio.framework.job.config.ScorpioJobProperties;
import com.lvpb.scorpio.framework.job.constant.JobConstants;
import com.lvpb.scorpio.framework.job.schedule.JobKeyCodec;
import com.lvpb.scorpio.framework.job.schedule.SchedulerManager;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.quartz.JobKey;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 启动对账：启用 rebuild、停用 pause、悬空删除（jdbc 且台账空则不删）。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class JobReconciliationService {

    private final JobConfigStore configStore;
    private final SchedulerManager schedulerManager;
    private final ScorpioJobProperties properties;

    /**
     * @param configStore      台账
     * @param schedulerManager Quartz
     * @param properties       分档
     */
    public JobReconciliationService(@Nullable JobConfigStore configStore, SchedulerManager schedulerManager,
                                    ScorpioJobProperties properties) {
        this.configStore = configStore;
        this.schedulerManager = schedulerManager;
        this.properties = properties;
    }

    /**
     * 执行对账。
     */
    public void reconcile() {
        try {
            List<JobConfig> all = configStore.listAll();
            Set<JobKey> existing = schedulerManager.existingJobKeys();
            Map<String, JobConfig> known = new HashMap<>();
            for (JobConfig config : all) {
                known.put(keyString(JobKeyCodec.encodeGroup(config.tenantId(), config.jobGroup()),
                        config.jobName()), config);
            }
            int rebuilt = 0;
            int paused = 0;
            for (JobConfig config : all) {
                boolean present = existing.stream().anyMatch(key ->
                        keyString(key.getGroup(), key.getName()).equals(
                                keyString(JobKeyCodec.encodeGroup(config.tenantId(), config.jobGroup()),
                                        config.jobName())));
                if (config.status() == 1) {
                    if (!present) {
                        schedulerManager.schedule(config);
                        rebuilt++;
                    }
                } else {
                    if (!present) {
                        schedulerManager.schedule(config);
                    }
                    schedulerManager.pause(config);
                    paused++;
                }
            }
            int removed = 0;
            boolean jdbcEmpty = properties.resolvedProfile() == JobProfile.JDBC && all.isEmpty();
            if (!jdbcEmpty) {
                for (JobKey key : existing) {
                    if (JobConstants.SYSTEM_GROUP.equals(key.getGroup())) {
                        continue;
                    }
                    String keyStr = keyString(key.getGroup(), key.getName());
                    if (!known.containsKey(keyStr) && Objects.nonNull(JobKeyCodec.decodeTenant(key.getGroup()))) {
                        schedulerManager.removeByKey(key);
                        removed++;
                    }
                }
            } else {
                log.warn("[scorpio][job] jdbc 台账为空，跳过删除 Quartz Job（防误删集群任务）");
            }
            log.info("[scorpio][job] 启动对账完成（台账 {} | Quartz {} | rebuild {} | pause {} | 删悬空 {}）",
                    all.size(), existing.size(), rebuilt, paused, removed);
        } catch (Exception e) {
            log.error("[scorpio][job] 启动对账异常: {}", e.getMessage(), e);
        }
    }

    private String keyString(String group, String name) {
        return group + "::" + name;
    }
}
