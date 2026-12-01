package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/**
 * 内存 JobConfigStore。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class MemoryJobConfigStore implements JobConfigStore {

    private final AtomicLong ids = new AtomicLong(2);
    private final Map<Long, JobConfig> configs = new ConcurrentHashMap<>();

    public MemoryJobConfigStore() {
        LocalDateTime now = LocalDateTime.now();
        configs.put(1L, new JobConfig(1L, 1L, "slice.ping", "demo", "ping",
                "slice.ping", JobConfig.SCHEDULE_CRON, "0 0 0 1 1 ? 2099", null,
                "Asia/Shanghai", null, 1, JobConfig.CONCURRENT_ALLOW,
                JobConfig.MISFIRE_DO_NOTHING, true, 0, null, null, now, now));
    }

    @Override
    public Optional<JobConfig> findById(Long id) {
        return Optional.ofNullable(configs.get(id));
    }

    @Override
    public List<JobConfig> listEnabled() {
        return configs.values().stream().filter(c -> c.status() == 1).toList();
    }

    @Override
    public JobConfig insert(JobConfig config) {
        long id = ids.getAndIncrement();
        JobConfig saved = new JobConfig(id, config.tenantId(), config.jobName(), config.jobGroup(),
                config.description(), config.handlerCode(), config.scheduleType(),
                config.cronExpression(), config.fireOnceTime(), config.timezone(), config.params(),
                config.status(), config.concurrentPolicy(), config.misfirePolicy(),
                config.idempotentFlag(), config.retryCount(), config.alarmTargets(),
                config.logRetentionDays(), config.createTime(), config.updateTime());
        configs.put(id, saved);
        return saved;
    }

    @Override
    public void update(JobConfig config) {
        configs.put(config.id(), config);
    }

    @Override
    public void deleteById(Long id) {
        configs.remove(id);
    }

    @Override
    public Optional<String> globalConfig(String key) {
        return Optional.empty();
    }
}
