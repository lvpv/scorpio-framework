package com.lvpb.scorpio.framework.plugin.runtime;

import javax.sql.DataSource;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * 插件可以注入的宿主类型。{@link DataSource} 永远不暴露。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class PluginApiCatalog {

    private final Set<Class<?>> apis;

    private PluginApiCatalog(Set<Class<?>> apis) {
        this.apis = apis;
    }

    /**
     * @return 空清单
     */
    public static PluginApiCatalog none() {
        return new PluginApiCatalog(Set.of());
    }

    /**
     * @param types 允许注入的类型。DataSource 即使列入也会被拒绝
     * @return 清单
     */
    public static PluginApiCatalog of(Class<?>... types) {
        Set<Class<?>> apis = new LinkedHashSet<>();
        if (Objects.nonNull(types)) {
            for (Class<?> type : types) {
                if (Objects.nonNull(type)) {
                    apis.add(type);
                }
            }
        }
        return new PluginApiCatalog(Set.copyOf(apis));
    }

    /**
     * @param type Bean 类型
     * @return 是否允许插件注入
     */
    public boolean exposes(Class<?> type) {
        if (Objects.isNull(type) || DataSource.class.isAssignableFrom(type)) {
            return false;
        }
        String name = type.getName();
        if (name.startsWith("javax.sql.") || name.startsWith("jakarta.sql.")) {
            return false;
        }
        for (Class<?> api : apis) {
            if (api.isAssignableFrom(type)) {
                return true;
            }
        }
        return false;
    }
}
