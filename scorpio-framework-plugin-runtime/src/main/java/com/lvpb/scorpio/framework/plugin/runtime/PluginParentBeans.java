package com.lvpb.scorpio.framework.plugin.runtime;

import java.util.Objects;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.ApplicationContext;

/**
 * 从宿主容器抄出白名单 Bean。插件子上下文的父工厂只包含这份清单。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class PluginParentBeans {

    private PluginParentBeans() {
    }

    /**
     * @param host    宿主
     * @param catalog 可注入类型
     * @return 父 Bean 工厂
     */
    public static ListableBeanFactory filter(ApplicationContext host, PluginApiCatalog catalog) {
        StaticListableBeanFactory factory = new StaticListableBeanFactory();
        if (Objects.isNull(host) || Objects.isNull(catalog)) {
            return factory;
        }
        for (String name : host.getBeanDefinitionNames()) {
            Class<?> type;
            try {
                type = host.getType(name, false);
            } catch (RuntimeException ex) {
                continue;
            }
            if (!catalog.exposes(type)) {
                continue;
            }
            factory.addBean(name, host.getBean(name));
        }
        return factory;
    }
}
