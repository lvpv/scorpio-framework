package com.lvpb.scorpio.framework.plugin.runtime;

import org.jspecify.annotations.Nullable;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.context.ApplicationContext;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.Objects;

/**
 * 在插件子上下文里按路径和方法找到处理器。插件不必自己启用 MVC。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class PluginHandlerLookup {

    private PluginHandlerLookup() {
    }

    /**
     * @param context 插件上下文
     * @param subPath 插件内路径
     * @param httpMethod HTTP 方法
     * @return 处理器；没有匹配时为 null
     */
    public static @Nullable HandlerMethod find(ApplicationContext context, String subPath, String httpMethod) {
        String want = normalize(subPath);
        for (String name : context.getBeanDefinitionNames()) {
            Object bean;
            try {
                bean = context.getBean(name);
            } catch (RuntimeException ex) {
                continue;
            }
            Class<?> type = ClassUtils.getUserClass(bean);
            String typePath = firstPath(AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class));
            for (Method candidate : type.getMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(candidate, RequestMapping.class);
                if (Objects.isNull(mapping) || !methodMatches(mapping, httpMethod)) {
                    continue;
                }
                if (want.equals(join(typePath, firstPath(mapping)))) {
                    return new HandlerMethod(bean, candidate);
                }
            }
        }
        return null;
    }

    private static boolean methodMatches(RequestMapping mapping, String httpMethod) {
        if (mapping.method().length == 0 || !StringUtils.hasText(httpMethod)) {
            return true;
        }
        for (RequestMethod method : mapping.method()) {
            if (method.name().equalsIgnoreCase(httpMethod)) {
                return true;
            }
        }
        return false;
    }

    private static String firstPath(@Nullable RequestMapping mapping) {
        if (Objects.isNull(mapping)) {
            return "";
        }
        String[] paths = mapping.path().length > 0 ? mapping.path() : mapping.value();
        if (paths.length == 0 || !StringUtils.hasText(paths[0])) {
            return "";
        }
        return paths[0];
    }

    private static String join(String prefix, String path) {
        if (!StringUtils.hasText(prefix)) {
            return normalize(path);
        }
        if (!StringUtils.hasText(path) || "/".equals(path)) {
            return normalize(prefix);
        }
        String left = normalize(prefix);
        if (left.endsWith("/")) {
            left = left.substring(0, left.length() - 1);
        }
        String right = path.startsWith("/") ? path : "/" + path;
        return left + right;
    }

    private static String normalize(String path) {
        if (!StringUtils.hasText(path)) {
            return "/";
        }
        return path.startsWith("/") ? path : "/" + path;
    }
}
