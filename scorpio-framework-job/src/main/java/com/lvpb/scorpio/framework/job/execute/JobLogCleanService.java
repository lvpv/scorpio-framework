package com.lvpb.scorpio.framework.job.execute;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.job.config.ScorpioJobProperties;
import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import com.lvpb.scorpio.framework.job.store.JobLogStore;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 日志清理服务（30 号 Q10——留存三层裁决序 + 随调度小批物理清理）。
 *
 * <p><b>三层判定</b>：任务级（config.logRetentionDays）&gt; 动态全局
 * （Store.globalConfig("log-retention-days")）&gt; 文件缺省（Properties）。
 * 无独立留存的任务用全局值批量删（单条 SQL）；有独立留存的按任务分组删。</p>
 *
 * @author lvpb
 */
@Slf4j
public class JobLogCleanService {

    private final JobConfigStore configStore;
    private final JobLogStore logStore;
    private final ScorpioJobProperties properties;

    /**
     * 构造注入（B-5-2：两 Store 可为 null——装配层 ObjectProvider 弱化传入，
     * 缺席由启动防线 JOB_STORE_REQUIRED 先行拦截，本服务不再假定非空）。
     *
     * @param configStore 配置 Store（可空——防线收口）
     * @param logStore    日志 Store（可空——防线收口）
     * @param properties  配置面（文件缺省档）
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
        try {
            int effectiveGlobal = resolveGlobalRetention();
            LocalDateTime globalBefore = LocalDateTime.now().minusDays(effectiveGlobal);
            // 有独立留存的任务分组清理
            List<JobConfig> retentionConfigs = logStore.listRetentionConfigs();
            int taskCleaned = 0;
            for (JobConfig config : retentionConfigs) {
                Integer retentionDays = config.logRetentionDays();
                if (ObjectUtil.isNull(retentionDays) || retentionDays <= 0) {
                    continue;  // 防御：Store 实现过滤语义差异时跳过（归全局档）
                }
                LocalDateTime before = LocalDateTime.now().minusDays(retentionDays);
                taskCleaned += logStore.cleanExpired(config.id(), before, properties.getCleanupBatch());
            }
            // 全局档清理（无独立留存的任务——Store 实现侧按"该任务无独立留存"语义删；
            // 传 jobConfigId=null 表示全局档）
            int globalCleaned = logStore.cleanExpired(null, globalBefore, properties.getCleanupBatch());
            if (taskCleaned + globalCleaned > 0) {
                log.info("[scorpio][job] 日志清理（任务级 {} 条 | 全局档 {} 条 | 生效全局 {} 天）",
                        taskCleaned, globalCleaned, effectiveGlobal);
            }
        } catch (Exception e) {
            log.warn("[scorpio][job] 日志清理轮异常（下一轮重试）: {}", e.getMessage());
        }
    }

    /**
     * 解析生效全局留存（动态全局 > 文件缺省——Q10 三层）。
     */
    private int resolveGlobalRetention() {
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
