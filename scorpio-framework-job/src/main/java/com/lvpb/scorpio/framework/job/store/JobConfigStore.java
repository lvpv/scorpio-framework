package com.lvpb.scorpio.framework.job.store;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * 任务配置存储。框架不提供管理端，由使用方实现，并在写入前校验处理器、重试和 CRON。
 *
 * <p><b>写入方</b>：system 管理端（CRUD 经此——框架不建 Controller）；写入端
 * 写入前应确认处理器已注册、重试与幂等声明一致、CRON 和时区合法。管理端
 * 调 {@link com.lvpb.scorpio.framework.job.registry.JobHandlerRegistry#assertRegistered}
 * 与 JobCronUtils 先行，框架执行链兜底。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public interface JobConfigStore {

    /**
     * 主键查配置。
     *
     * @param id 配置 ID
     * @return 配置
     */
    Optional<JobConfig> findById(Long id);

    /**
     * 全量启用配置（启动对账自愈消费）。
     *
     * @return 启用中的配置集
     */
    List<JobConfig> listEnabled();

    /**
     * 全量配置（含停用——对账 pause，禁止把停用当悬空删除）。
     *
     * @return 全部配置
     */
    List<JobConfig> listAll();

    /**
     * 新增配置（管理端）。
     *
     * @param config 配置
     * @return 落库后（含生成 id）
     */
    JobConfig insert(JobConfig config);

    /**
     * 更新配置（管理端）。
     *
     * @param config 配置（id 必填）
     */
    void update(JobConfig config);

    /**
     * 删除配置（管理端——硬删；Quartz 侧 Job 由管理端先删）。
     *
     * @param id 配置 ID
     */
    void deleteById(Long id);

    /**
     * 全局配置键值（动态全局配置载体——三层第二档）。
     *
     * @param key 配置键（如 log-retention-days）
     * @return 值；无则空
     */
    Optional<String> globalConfig(String key);

    /**
     * 写入动态全局键（热刷留存等）。
     *
     * @param key   键
     * @param value 值；null 删除
     */
    default void putGlobalConfig(String key, @Nullable String value) {
    }

    /**
     * 变更回调（对账自愈触发位——配置变更后管理端调，框架即时对账）。
     */
    default void markChanged() {
    }
}
