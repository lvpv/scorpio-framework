package com.lvpb.scorpio.framework.core.spi;

import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.NonNull;

import java.util.List;

/**
 * {@link RequireSpi} 解析结果。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public record SpiRequirement(String module, List<Class<?>> required, List<Class<?>> optional) {

    public static SpiRequirement from(@NonNull Class<?> configurationClass) {
        RequireSpi annotation = configurationClass.getAnnotation(RequireSpi.class);
        if (ObjectUtil.isNull(annotation)) {
            return new SpiRequirement(moduleNameOf(configurationClass), List.of(), List.of());
        }
        return new SpiRequirement(
                moduleNameOf(configurationClass),
                List.of(annotation.value()),
                List.of(annotation.optional()));
    }

    private static String moduleNameOf(Class<?> configurationClass) {
        String simpleName = configurationClass.getSimpleName();
        String stripped = simpleName.endsWith("AutoConfiguration")
                ? simpleName.substring(0, simpleName.length() - "AutoConfiguration".length())
                : simpleName;
        return "scorpio-framework-" + stripped.toLowerCase();
    }
}
