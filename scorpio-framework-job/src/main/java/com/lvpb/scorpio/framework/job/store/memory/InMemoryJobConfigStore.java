package com.lvpb.scorpio.framework.job.store.memory;

import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 任务配置的进程内实现。重启即丢。
 *
 * @author lvpb
 */
public class InMemoryJobConfigStore implements JobConfigStore {

    private final AtomicLong ids = new AtomicLong(1);
    private final ConcurrentHashMap<Long, JobConfig> configs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> globals = new ConcurrentHashMap<>();

    @Override
    public Optional<JobConfig> findById(Long id) {
        return Optional.ofNullable(configs.get(id));
    }

    @Override
    public List<JobConfig> listEnabled() {
        return configs.values().stream().filter(row -> row.status() == 1).toList();
    }

    @Override
    public List<JobConfig> listAll() {
        return List.copyOf(configs.values());
    }

    @Override
    public JobConfig insert(JobConfig config) {
        long id = config.id() == null ? ids.getAndIncrement() : config.id();
        JobConfig stored = new JobConfig(
                id, config.tenantId(), config.jobName(), config.jobGroup(), config.description(),
                config.handlerCode(), config.scheduleType(), config.cronExpression(), config.fireOnceTime(),
                config.timezone(), config.params(), config.status(), config.concurrentPolicy(),
                config.misfirePolicy(), config.idempotentFlag(), config.retryCount(),
                config.retryIntervalMs(), config.monitorTimeoutMs(), config.alarmTargets(),
                config.logRetentionDays(), config.createTime(), config.updateTime());
        configs.put(id, stored);
        return stored;
    }

    @Override
    public void update(JobConfig config) {
        if (config.id() != null) {
            configs.put(config.id(), config);
        }
    }

    @Override
    public void deleteById(Long id) {
        configs.remove(id);
    }

    @Override
    public Optional<String> globalConfig(String key) {
        return Optional.ofNullable(globals.get(key));
    }

    @Override
    public void putGlobalConfig(String key, @Nullable String value) {
        if (value == null) {
            globals.remove(key);
        } else {
            globals.put(key, value);
        }
    }
}
