package com.lvpb.scorpio.framework.cache.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * cache 机制失败原因（非对外 11 位码——启动期校验与门面误用）。
 *
 * <p>运行期读写/广播/锁失败一律 fail-open 降级穿透，不抛本枚举。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum CacheReason implements FrameworkReason {

    /**
     * 缓存定义冲突（同名定义不等：参数/类型任一不同——启动期 fail-fast）
     */
    CACHE_DEFINITION_CONFLICT("缓存定义冲突——同名缓存参数/类型不一致，请检查 @ScorpioCacheConfig 声明或 register() 注册"),

    /**
     * 缓存名未注册（门面/注解引用了未注册的 cacheName）
     */
    CACHE_NAME_UNREGISTERED("缓存名未注册——请先以 @ScorpioCacheConfig 声明或 CacheClient.register() 注册"),

    /**
     * 缓存配置非法（缓存名模式/TTL 格式/模式枚举解析失败——启动期暴露）
     */
    CACHE_CONFIG_INVALID("缓存配置非法——请检查缓存名模式/TTL 格式（24h|30m|30s）");

    /** 可读说明 */
    private final String message;

    /**
     * @param message 可读说明
     */
    CacheReason(String message) {
        this.message = message;
    }

    /**
     * 失败原因所属模块的短名。
     *
     * @return 模块短名
     */
    @Override
    public String module() {
        return "cache";
    }

    /**
     * 稳定原因名，取枚举常量名。
     *
     * @return 原因名
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 给人和日志看的说明。
     *
     * @return 可读说明
     */
    @Override
    public String message() {
        return message;
    }
}