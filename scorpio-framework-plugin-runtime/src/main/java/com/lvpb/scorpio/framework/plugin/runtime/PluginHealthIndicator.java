package com.lvpb.scorpio.framework.plugin.runtime;

/**
 * 插件可选的就绪探针。没有该 Bean 时，只要扫描到组件即视为健康。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public interface PluginHealthIndicator {

    /**
     * @return 是否可以替换当前映射
     */
    boolean healthy();
}
