package com.lvpb.scorpio.framework.plugin.feature;

import org.springframework.context.ApplicationContext;

import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * 收集容器里 {@link RequiresFeature} 声明的功能码，供 STARTUP 快照使用。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class RequiresFeatureCodes {

    private RequiresFeatureCodes() {
    }

    /**
     * @param context 应用上下文
     * @return 功能码
     */
    public static Set<String> collect(ApplicationContext context) {
        Set<String> codes = new LinkedHashSet<>();
        for (String name : context.getBeanDefinitionNames()) {
            Class<?> type;
            try {
                type = context.getType(name);
            } catch (RuntimeException ex) {
                continue;
            }
            if (Objects.isNull(type)) {
                continue;
            }
            RequiresFeature onType = type.getAnnotation(RequiresFeature.class);
            if (Objects.nonNull(onType) && !onType.value().isBlank()) {
                codes.add(onType.value());
            }
            for (Method method : type.getDeclaredMethods()) {
                RequiresFeature onMethod = method.getAnnotation(RequiresFeature.class);
                if (Objects.nonNull(onMethod) && !onMethod.value().isBlank()) {
                    codes.add(onMethod.value());
                }
            }
        }
        return Set.copyOf(codes);
    }
}
