package com.lvpb.scorpio.framework.job.store.memory;

import com.lvpb.scorpio.framework.job.store.JobConfig;
import com.lvpb.scorpio.framework.job.store.JobConfigStore;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 任务配置的进程内实现。重启即丢。
 *
 * @author lvpb
 * @since 2026-12-03
 */
public class InMemoryJobConfigStore implements JobConfigStore {

    private final AtomicLong ids = new AtomicLong(1);
    private final ConcurrentHashMap<Long, JobConfig> configs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> globals = new ConcurrentHashMap<>();

    /**
     * 返回查找按标识。
     *
     * @param id 标识
     * @return 结果
     */
    @Override
    public Optional<JobConfig> findById(Long id) {
        return Optional.ofNullable(configs.get(id));
    }

    /**
     * 返回列出是否启用。
     *
     * @return 结果
     */
    @Override
    public List<JobConfig> listEnabled() {
        return configs.values().stream().filter(row -> row.status() == 1).toList();
    }

    /**
     * 返回列出All。
     *
     * @return 结果
     */
    @Override
    public List<JobConfig> listAll() {
        return List.copyOf(configs.values());
    }

    /**
     * 插入并返回保存后的记录。
     *
     * @param config 配置
     * @return 结果
     */
    @Override
    public JobConfig insert(JobConfig config) {
        long id = Objects.isNull(config.id()) ? ids.getAndIncrement() : config.id();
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

    /**
     * 更新。
     *
     * @param config 配置
     */
    @Override
    public void update(JobConfig config) {
        if (Objects.nonNull(config.id())) {
            configs.put(config.id(), config);
        }
    }

    /**
     * 删除按标识。
     *
     * @param id 标识
     */
    @Override
    public void deleteById(Long id) {
        configs.remove(id);
    }

    /**
     * 读取全局配置。
     *
     * @param key 键
     * @return 结果
     */
    @Override
    public Optional<String> globalConfig(String key) {
        return Optional.ofNullable(globals.get(key));
    }

    /**
     * putGlobal配置。
     *
     * @param key 键
     * @param value 值
     */
    @Override
    public void putGlobalConfig(String key, @Nullable String value) {
        if (Objects.isNull(value)) {
            globals.remove(key);
        } else {
            globals.put(key, value);
        }
    }
}
