package com.lvpb.scorpio.framework.trans.spi;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 按给定顺序拼接多个 {@link DictLabelProvider}。先返回非空标签的胜出。
 *
 * @author lvpb
 */
@Slf4j
public final class CompositeDictLabelProvider implements DictLabelProvider {

    private final List<DictLabelProvider> delegates;

    /**
     * @param delegates 已按 {@code @Order} 排好的实现；允许空
     */
    public CompositeDictLabelProvider(@Nullable List<DictLabelProvider> delegates) {
        List<DictLabelProvider> copied = new ArrayList<>();
        if (delegates != null) {
            for (DictLabelProvider delegate : delegates) {
                if (delegate != null) {
                    copied.add(delegate);
                }
            }
        }
        this.delegates = List.copyOf(copied);
        Set<Class<?>> warned = new HashSet<>();
        for (DictLabelProvider delegate : this.delegates) {
            Class<?> type = ClassUtils.getUserClass(delegate);
            if (warned.add(type) && !overridesLabelsOf(delegate)) {
                log.warn("[scorpio][trans] DictLabelProvider 未覆盖 labelsOf，批查将退化为逐条 labelOf: {}",
                        type.getName());
            }
        }
    }

    /**
     * 用户类是否覆盖了 {@link DictLabelProvider#labelsOf} 默认方法。
     *
     * @param provider 实现
     * @return 覆盖了批量方法时为 true
     */
    public static boolean overridesLabelsOf(DictLabelProvider provider) {
        Class<?> type = ClassUtils.getUserClass(provider);
        try {
            Method method = type.getMethod("labelsOf", String.class, Collection.class, Long.class);
            return method.getDeclaringClass() != DictLabelProvider.class;
        } catch (NoSuchMethodException ex) {
            return false;
        }
    }

    @Override
    public @Nullable String labelOf(String dictType, String value, @Nullable Long tenantId) {
        for (DictLabelProvider delegate : delegates) {
            String label = delegate.labelOf(dictType, value, tenantId);
            if (label != null) {
                return label;
            }
        }
        return null;
    }

    @Override
    public Map<String, String> labelsOf(String dictType, Collection<String> values, @Nullable Long tenantId) {
        Map<String, String> result = new LinkedHashMap<>();
        if (values == null || values.isEmpty() || delegates.isEmpty()) {
            return result;
        }
        List<String> pending = new ArrayList<>();
        for (String value : values) {
            if (value != null) {
                pending.add(value);
            }
        }
        for (DictLabelProvider delegate : delegates) {
            if (pending.isEmpty()) {
                break;
            }
            Map<String, String> part = delegate.labelsOf(dictType, List.copyOf(pending), tenantId);
            if (part == null || part.isEmpty()) {
                continue;
            }
            for (Map.Entry<String, String> entry : part.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                result.putIfAbsent(entry.getKey(), entry.getValue());
            }
            pending.removeIf(result::containsKey);
        }
        return result;
    }

    @Override
    public Map<String, String> allLabels(String dictType, @Nullable Long tenantId) {
        Map<String, String> merged = new LinkedHashMap<>();
        for (DictLabelProvider delegate : delegates) {
            Map<String, String> part = delegate.allLabels(dictType, tenantId);
            if (part == null || part.isEmpty()) {
                continue;
            }
            for (Map.Entry<String, String> entry : part.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                merged.putIfAbsent(entry.getKey(), entry.getValue());
            }
        }
        return merged;
    }
}
