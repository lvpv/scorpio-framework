package com.lvpb.scorpio.framework.job.execute;

import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.job.config.ScorpioJobProperties;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 日志清理。留存天数按任务级、动态全局、文件缺省的顺序取值，并随调度小批删除。
 *
 * <p><b>三层判定</b>：任务级（config.logRetentionDays）&gt; 动态全局
 * （Store.globalConfig("log-retention-days")）&gt; 文件缺省（Properties）。
 * 无独立留存的任务用全局值批量删（单条 SQL）；有独立留存的按任务分组删。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
public class JobLogCleanService {

    private final JobConfigStore configStore;
    private final JobLogStore logStore;
    private final ScorpioJobProperties properties;

    /**
     * 存储可以先为空。缺席时启动检查以 {@code JOB_STORE_REQUIRED} 失败。
     *
     * @param configStore 配置存储，可空
     * @param logStore    日志存储，可空
     * @param properties  配置，提供文件里的缺省留存天数
     */
    public JobLogCleanService(@Nullable JobConfigStore configStore, @Nullable JobLogStore logStore,
                              ScorpioJobProperties properties) {
        this.configStore = configStore;
        this.logStore = logStore;
        this.properties = properties;
    }

    /**
     * 执行一轮清理（随调度跑——LIMIT 小批防长事务锁表）。
     */
    public void cleanRound() {
        if (Objects.isNull(configStore) || Objects.isNull(logStore)) {
            return;
        }
        try {
            int effectiveGlobal = resolveGlobalRetention();
            LocalDateTime globalBefore = LocalDateTime.now().minusDays(effectiveGlobal);
            List<JobConfig> all = configStore.listAll();
            int taskCleaned = 0;
            java.util.ArrayList<Long> exclude = new java.util.ArrayList<>();
            for (JobConfig config : all) {
                Integer retentionDays = config.logRetentionDays();
                if (Objects.isNull(retentionDays) || retentionDays <= 0) {
                    continue;
                }
                exclude.add(config.id());
                LocalDateTime before = LocalDateTime.now().minusDays(retentionDays);
                taskCleaned += logStore.cleanExpired(config.id(), before, properties.getCleanupBatch());
            }
            int globalCleaned = logStore.cleanGlobalExpired(globalBefore, exclude, properties.getCleanupBatch());
            if (taskCleaned + globalCleaned > 0) {
                log.info("[scorpio][job] 日志清理（任务级 {} 条 | 全局档 {} 条 | 生效全局 {} 天）",
                        taskCleaned, globalCleaned, effectiveGlobal);
            }
        } catch (Exception e) {
            log.warn("[scorpio][job] 日志清理轮异常（下一轮重试）: {}", e.getMessage());
        }
    }

    /**
     * 解析生效全局留存（动态全局 > 文件缺省——三层）。
     */
    private int resolveGlobalRetention() {
        if (Objects.isNull(configStore)) {
            return properties.getLogRetentionDays();
        }
        return configStore.globalConfig("log-retention-days")
                .map(value -> {
                    try {
                        return Integer.parseInt(value.trim());
                    } catch (NumberFormatException e) {
                        return properties.getLogRetentionDays();
                    }
                })
                .filter(days -> days > 0)
                .orElse(properties.getLogRetentionDays());
    }
}
