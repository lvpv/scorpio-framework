package com.lvpb.scorpio.framework.trans.core;

import com.lvpb.scorpio.framework.core.action.ActionResult;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.core.page.PageResult;
import com.lvpb.scorpio.framework.trans.annotation.Translate;
import com.lvpb.scorpio.framework.trans.cache.TransCache;
import com.lvpb.scorpio.framework.trans.cache.TransCacheKey;
import com.lvpb.scorpio.framework.trans.config.ScorpioTransProperties;
import com.lvpb.scorpio.framework.trans.core.TransFieldMetaResolver.TransFieldMeta;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import com.lvpb.scorpio.framework.trans.handler.EnumTranslateHandler;
import com.lvpb.scorpio.framework.trans.mask.TransMasker;
import com.lvpb.scorpio.framework.trans.spi.CompositeDictLabelProvider;
import com.lvpb.scorpio.framework.trans.spi.DictLabelProvider;
import com.lvpb.scorpio.framework.trans.spi.DisplayNameProvider;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 展示翻译。注解路径与 {@link #translateRows} 共用批查和缓存。编程式调用就地回填。
 *
 * <p>无租户不写成 1。{@code tenant-isolation=true} 且无租户时不查、不缓存。
 * {@code maskType} 非空时脱敏必须成功。</p>
 *
 * @author lvpb
 */
@Slf4j
public class TranslationService {

    private static final String JDK_PREFIX_JAVA = "java.";
    private static final String JDK_PREFIX_JDK = "jdk.";

    private static final ClassValue<List<Field>> INSTANCE_FIELDS_CACHE = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            List<Field> fields = new ArrayList<>();
            Class<?> current = type;
            while (current != null && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    field.setAccessible(true);
                    fields.add(field);
                }
                current = current.getSuperclass();
            }
            return List.copyOf(fields);
        }
    };

    private final ScorpioTransProperties properties;
    private final DictLabelProvider dictLabels;
    private final Map<String, DisplayNameProvider> nameProviders;
    private final @Nullable TransCache cache;
    private final @Nullable TransMasker masker;
    private final Map<String, ExportSnapshot> exportMaps = new ConcurrentHashMap<>();

    /**
     * @param properties     配置
     * @param dictProviders  字典实现，按 {@code @Order} 已排好；可空
     * @param nameProviders  展示名实现；同一 type 多个则失败
     * @param cache          翻译缓存；可空表示不缓存
     * @param masker         脱敏桥；可空。字段带 maskType 时缺失即失败
     */
    public TranslationService(ScorpioTransProperties properties,
                              @Nullable List<DictLabelProvider> dictProviders,
                              @Nullable List<DisplayNameProvider> nameProviders,
                              @Nullable TransCache cache,
                              @Nullable TransMasker masker) {
        this.properties = properties;
        this.dictLabels = new CompositeDictLabelProvider(dictProviders);
        this.nameProviders = registerNames(nameProviders);
        this.cache = cache;
        this.masker = masker;
    }

    /**
     * 就地翻译。先拆 {@link ActionResult#getData()}，再翻分页、列表和带 {@link Translate} 的对象。
     * 拆完仍不认识则 warn。
     *
     * @param result 返回值
     */
    public void translate(@Nullable Object result) {
        Object target = unwrap(result);
        if (target == null) {
            return;
        }
        List<TransWork> works = new ArrayList<>();
        IdentityHashMap<Object, Boolean> visited = new IdentityHashMap<>();
        Set<Class<?>> recordWarned = new HashSet<>();
        if (target instanceof PageResult<?> page) {
            collectAll(page.getList(), 0, visited, recordWarned, works);
        } else if (target instanceof Iterable<?> iterable) {
            collectAll(iterable, 0, visited, recordWarned, works);
        } else if (target.getClass().isRecord() || isTranslateClass(target.getClass())) {
            collect(target, 0, visited, recordWarned, works);
        } else {
            log.warn("[scorpio][trans] 不认识的返回类型，未翻译: {}", target.getClass().getName());
        }
        dispatch(works);
    }

    /**
     * 按列规格翻译行。不反射扫描 Map，不递归进入嵌套 Map。
     *
     * @param rows  行
     * @param specs 列规格
     */
    public void translateRows(@Nullable List<? extends Map<String, Object>> rows,
                              @Nullable List<TransFieldSpec> specs) {
        if (rows == null || rows.isEmpty() || specs == null || specs.isEmpty()) {
            return;
        }
        List<TransWork> works = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (row == null) {
                continue;
            }
            for (TransFieldSpec spec : specs) {
                if (spec == null) {
                    continue;
                }
                Object raw = row.get(spec.source());
                if (raw == null) {
                    continue;
                }
                List<String> values = TransTarget.normalize(raw, spec.joinSeparator());
                if (values.isEmpty()) {
                    continue;
                }
                works.add(TransWork.forRow(row, spec, values));
            }
        }
        dispatch(works);
    }

    /**
     * 导出用的值到标签。同一字典类型在缓存失效前复用一份映射，并写入字典缓存。
     * 未命中返回原值。隔离开启且无租户时不查、不缓存。
     *
     * @param dictType 字典类型
     * @param value    字典值
     * @return 标签；值为 null 时返回 null
     */
    public @Nullable String exportLabel(@Nullable String dictType, @Nullable String value) {
        if (value == null) {
            return null;
        }
        if (dictType == null || dictType.isEmpty() || skipIsolated()) {
            return value;
        }
        Long tenantId = TenantContext.getTenantId();
        String mapKey = TransCacheKey.tenantSegment(tenantId) + '\0' + dictType;
        ExportSnapshot snapshot = exportMaps.computeIfAbsent(mapKey, key -> loadExportSnapshot(dictType, tenantId));
        String known = snapshot.valueToLabel.get(value);
        if (known != null) {
            return known;
        }
        if (snapshot.complete || snapshot.misses.contains(value)) {
            return value;
        }
        String cached = readCache(TransCacheKey.ofDict(tenantId, dictType, value));
        if (cached != null) {
            snapshot.valueToLabel.put(value, cached);
            return cached;
        }
        try {
            Map<String, String> found = dictLabels.labelsOf(dictType, List.of(value), tenantId);
            String resolved = found == null ? null : found.get(value);
            if (resolved != null) {
                snapshot.valueToLabel.put(value, resolved);
                writeCache(TransCacheKey.ofDict(tenantId, dictType, value), resolved);
                return resolved;
            }
        } catch (RuntimeException ex) {
            handleProviderError("dict", dictType, 1, ex);
        }
        snapshot.misses.add(value);
        return value;
    }

    /**
     * 标签到值，供下拉和导入校验。不做展示层反向翻译。
     *
     * @param dictType 字典类型
     * @return 标签到值；隔离且无租户时为空
     */
    public Map<String, String> dictEntries(@Nullable String dictType) {
        if (dictType == null || dictType.isEmpty() || skipIsolated()) {
            return Map.of();
        }
        try {
            Map<String, String> labels = dictLabels.allLabels(dictType, TenantContext.getTenantId());
            if (labels == null || labels.isEmpty()) {
                return Map.of();
            }
            Map<String, String> copy = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : labels.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    copy.put(entry.getKey(), entry.getValue());
                }
            }
            return Collections.unmodifiableMap(copy);
        } catch (RuntimeException ex) {
            handleProviderError("dict", dictType, 0, ex);
            return Map.of();
        }
    }

    /**
     * 字典变更后只清字典缓存和导出映射。不清展示名，也不动 inlineLabels。
     */
    public void clearDictCache() {
        exportMaps.clear();
        if (cache != null) {
            cache.clearDict();
        }
    }

    private ExportSnapshot loadExportSnapshot(String dictType, @Nullable Long tenantId) {
        Map<String, String> valueToLabel = new ConcurrentHashMap<>();
        try {
            Map<String, String> labelToValue = dictLabels.allLabels(dictType, tenantId);
            if (labelToValue != null) {
                for (Map.Entry<String, String> entry : labelToValue.entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) {
                        continue;
                    }
                    valueToLabel.putIfAbsent(entry.getValue(), entry.getKey());
                }
            }
        } catch (RuntimeException ex) {
            handleProviderError("dict", dictType, valueToLabel.size(), ex);
        }
        valueToLabel.forEach((item, label) -> writeCache(TransCacheKey.ofDict(tenantId, dictType, item), label));
        return new ExportSnapshot(valueToLabel);
    }

    private static Object unwrap(@Nullable Object result) {
        Object current = result;
        int guard = 0;
        while (current instanceof ActionResult<?> action && guard < 8) {
            current = action.getData();
            guard++;
        }
        return current;
    }

    private void collectAll(@Nullable Iterable<?> beans, int depth,
                            IdentityHashMap<Object, Boolean> visited,
                            Set<Class<?>> recordWarned,
                            List<TransWork> works) {
        if (beans == null) {
            return;
        }
        for (Object bean : beans) {
            collect(bean, depth, visited, recordWarned, works);
        }
    }

    private void collect(@Nullable Object bean, int depth,
                         IdentityHashMap<Object, Boolean> visited,
                         Set<Class<?>> recordWarned,
                         List<TransWork> works) {
        if (bean == null) {
            return;
        }
        if (depth > properties.getMaxDepth()) {
            log.warn("[scorpio][trans] 嵌套深度超上限，停止该分支: depth={} max={} class={}",
                    depth, properties.getMaxDepth(), bean.getClass().getSimpleName());
            return;
        }
        if (visited.containsKey(bean)) {
            return;
        }
        Class<?> clazz = bean.getClass();
        if (clazz.isRecord()) {
            if (recordWarned.add(clazz)) {
                log.warn("[scorpio][trans] record 不可回填，已跳过: {}", clazz.getName());
            }
            return;
        }
        if (isJdkClass(clazz)) {
            return;
        }
        Translate translate = clazz.getAnnotation(Translate.class);
        if (translate == null || !translate.enabled()) {
            return;
        }
        visited.put(bean, Boolean.TRUE);
        for (TransFieldMeta meta : TransFieldMetaResolver.resolve(clazz)) {
            collectField(bean, meta, depth, visited, recordWarned, works);
        }
        for (Field field : INSTANCE_FIELDS_CACHE.get(clazz)) {
            try {
                recurseNested(field.get(bean), depth, visited, recordWarned, works);
            } catch (IllegalAccessException ignored) {
                // 嵌套遍历读失败则跳过该字段
            }
        }
    }

    private void collectField(Object bean, TransFieldMeta meta, int depth,
                              IdentityHashMap<Object, Boolean> visited,
                              Set<Class<?>> recordWarned,
                              List<TransWork> works) {
        try {
            Object raw = meta.sourceField().get(bean);
            if (raw == null) {
                return;
            }
            List<String> values = TransTarget.normalize(raw, meta.joinSeparator());
            if (!values.isEmpty()) {
                works.add(TransWork.forBean(bean, meta, values, enumClassOf(meta)));
            }
            recurseNested(raw, depth, visited, recordWarned, works);
        } catch (IllegalAccessException ex) {
            log.warn("[scorpio][trans] 字段读取失败（跳过）: {}.{}",
                    bean.getClass().getSimpleName(), meta.sourceField().getName(), ex);
        }
    }

    private void recurseNested(@Nullable Object raw, int depth,
                               IdentityHashMap<Object, Boolean> visited,
                               Set<Class<?>> recordWarned,
                               List<TransWork> works) {
        if (raw == null) {
            return;
        }
        if (raw instanceof Iterable<?> iterable) {
            for (Object element : iterable) {
                if (element != null && isTranslateClass(element.getClass())) {
                    collect(element, depth + 1, visited, recordWarned, works);
                }
            }
            return;
        }
        if (raw.getClass().isArray() && !raw.getClass().getComponentType().isPrimitive()) {
            int length = Array.getLength(raw);
            for (int i = 0; i < length; i++) {
                Object element = Array.get(raw, i);
                if (element != null && isTranslateClass(element.getClass())) {
                    collect(element, depth + 1, visited, recordWarned, works);
                }
            }
            return;
        }
        if (isTranslateClass(raw.getClass())) {
            collect(raw, depth + 1, visited, recordWarned, works);
        }
    }

    private void dispatch(List<TransWork> works) {
        if (works.isEmpty()) {
            return;
        }
        Map<String, List<TransWork>> dictGroups = new LinkedHashMap<>();
        Map<String, List<TransWork>> nameGroups = new LinkedHashMap<>();
        List<TransWork> local = new ArrayList<>();
        for (TransWork work : works) {
            switch (work.route) {
                case DICT -> dictGroups.computeIfAbsent(work.dictType, key -> new ArrayList<>()).add(work);
                case NAME -> nameGroups.computeIfAbsent(work.nameType, key -> new ArrayList<>()).add(work);
                case ENUM, INLINE -> local.add(work);
            }
        }
        for (Map.Entry<String, List<TransWork>> entry : dictGroups.entrySet()) {
            fillWorks(entry.getValue(), batchQueryDict(entry.getKey(), entry.getValue()));
        }
        for (Map.Entry<String, List<TransWork>> entry : nameGroups.entrySet()) {
            fillWorks(entry.getValue(), batchQueryNames(entry.getKey(), entry.getValue()));
        }
        if (!local.isEmpty()) {
            fillWorks(local, Map.of());
        }
    }

    private Map<String, String> batchQueryDict(String dictType, List<TransWork> works) {
        if (skipIsolated()) {
            return Map.of();
        }
        Long tenantId = TenantContext.getTenantId();
        Map<String, String> result = new LinkedHashMap<>();
        Set<String> missed = unread(TransCacheKey.PROVIDER_DICT, dictType, works, tenantId, result);
        if (missed.isEmpty()) {
            return result;
        }
        for (List<String> batch : partition(missed, properties.getMaxBatchSize())) {
            try {
                Map<String, String> found = dictLabels.labelsOf(dictType, batch, tenantId);
                accept(found, result, tenantId, dictType, true);
            } catch (RuntimeException ex) {
                handleProviderError("dict", dictType, batch.size(), ex);
            }
        }
        return result;
    }

    private Map<String, String> batchQueryNames(String type, List<TransWork> works) {
        if (skipIsolated()) {
            return Map.of();
        }
        Long tenantId = TenantContext.getTenantId();
        Map<String, String> result = new LinkedHashMap<>();
        DisplayNameProvider provider = nameProviders.get(type);
        if (provider == null) {
            log.warn("[scorpio][trans] 展示名 Provider 未注册: type={}", type);
            return result;
        }
        Set<String> missed = unread(type, "", works, tenantId, result);
        if (missed.isEmpty()) {
            return result;
        }
        for (List<String> batch : partition(missed, properties.getMaxBatchSize())) {
            try {
                Map<String, String> found = provider.batchNames(batch, tenantId);
                accept(found, result, tenantId, type, false);
            } catch (RuntimeException ex) {
                handleProviderError("name", type, batch.size(), ex);
            }
        }
        return result;
    }

    private Set<String> unread(String providerKey, String type, List<TransWork> works,
                               @Nullable Long tenantId, Map<String, String> result) {
        Set<String> missed = new LinkedHashSet<>();
        for (String value : collectValues(works)) {
            TransCacheKey key = TransCacheKey.PROVIDER_DICT.equals(providerKey)
                    ? TransCacheKey.ofDict(tenantId, type, value)
                    : TransCacheKey.ofName(tenantId, providerKey, value);
            String cached = readCache(key);
            if (cached != null) {
                result.put(value, cached);
            } else {
                missed.add(value);
            }
        }
        return missed;
    }

    private void accept(@Nullable Map<String, String> found, Map<String, String> result,
                        @Nullable Long tenantId, String type, boolean dict) {
        if (found == null || found.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> entry : found.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            result.put(entry.getKey(), entry.getValue());
            TransCacheKey key = dict
                    ? TransCacheKey.ofDict(tenantId, type, entry.getKey())
                    : TransCacheKey.ofName(tenantId, type, entry.getKey());
            writeCache(key, entry.getValue());
        }
    }

    private void fillWorks(List<TransWork> works, Map<String, String> labels) {
        for (TransWork work : works) {
            try {
                fillOne(work, labels);
            } catch (FrameworkException ex) {
                throw ex;
            } catch (Exception ex) {
                log.warn("[scorpio][trans] 回填失败（跳过）: target={}", targetName(work), ex);
            }
        }
    }

    private void fillOne(TransWork work, Map<String, String> labels) throws IllegalAccessException {
        if (work.maskType != null && !work.maskType.isEmpty() && masker == null) {
            throw new FrameworkException(TransReason.TRANS_MASK_REQUIRED, "maskType 已配置但脱敏能力不在");
        }
        List<String> resolved = new ArrayList<>(work.sourceValues.size());
        for (String value : work.sourceValues) {
            resolved.add(lookup(work, value, labels));
        }
        write(work, render(work, resolved));
    }

    private @Nullable String lookup(TransWork work, String value, Map<String, String> labels) {
        String found = switch (work.route) {
            case DICT, NAME -> labels.get(value);
            case INLINE -> work.inlineLabels == null ? null : work.inlineLabels.get(value);
            case ENUM -> enumLabel(work.enumClass, value);
        };
        return resolveUnknown(value, found);
    }

    private @Nullable String resolveUnknown(String value, @Nullable String label) {
        if (label != null) {
            return label;
        }
        return switch (properties.getUnknownValuePolicy()) {
            case KEEP_VALUE -> value;
            case NULL -> null;
            case EMPTY -> "";
            case PLACEHOLDER -> properties.getPlaceholderText();
        };
    }

    private Object render(TransWork work, List<String> resolved) {
        if (work.collectionTarget) {
            List<String> items = new ArrayList<>(resolved.size());
            for (String item : resolved) {
                items.add(mask(work.maskType, item));
            }
            return items;
        }
        // 单值 NULL 必须是 null，不能拼成空串
        if (resolved.size() == 1) {
            return mask(work.maskType, resolved.getFirst());
        }
        String separator = work.joinSeparator == null || work.joinSeparator.isEmpty() ? "" : work.joinSeparator;
        String joined = resolved.stream().filter(Objects::nonNull).collect(Collectors.joining(separator));
        return mask(work.maskType, joined);
    }

    private @Nullable String mask(String maskType, @Nullable String text) {
        if (maskType == null || maskType.isEmpty() || text == null) {
            return text;
        }
        TransMasker current = masker;
        if (current == null) {
            throw new FrameworkException(TransReason.TRANS_MASK_REQUIRED, "maskType 已配置但脱敏能力不在");
        }
        try {
            return current.mask(maskType, text);
        } catch (FrameworkException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new FrameworkException(TransReason.TRANS_MASK_REQUIRED, "脱敏失败", ex);
        }
    }

    private static @Nullable String enumLabel(@Nullable Class<? extends Enum<?>> enumClass, String raw) {
        if (enumClass == null || raw == null) {
            return null;
        }
        for (Enum<?> constant : enumClass.getEnumConstants()) {
            if (constant.name().equals(raw)) {
                return EnumTranslateHandler.labelOf(constant);
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Class<? extends Enum<?>> enumClassOf(TransFieldMeta meta) {
        if (!meta.isEnumRoute()) {
            return null;
        }
        Field field = meta.sourceField();
        if (field.getType().isEnum()) {
            return (Class<? extends Enum<?>>) field.getType();
        }
        Type generic = field.getGenericType();
        if (generic instanceof ParameterizedType parameterized) {
            Type[] arguments = parameterized.getActualTypeArguments();
            if (arguments.length == 1 && arguments[0] instanceof Class<?> element && element.isEnum()) {
                return (Class<? extends Enum<?>>) element;
            }
        }
        return null;
    }

    private void handleProviderError(String providerKind, String type, int batchSize, Exception ex) {
        if (properties.isStrictProviderErrors()) {
            if (ex instanceof FrameworkException framework) {
                throw framework;
            }
            String message = ex.getMessage() == null ? TransReason.TRANS_PROVIDER_FAILED.message() : ex.getMessage();
            throw new FrameworkException(TransReason.TRANS_PROVIDER_FAILED, message, ex);
        }
        log.warn("[scorpio][trans] Provider 批查失败（本批按未知值策略）: provider={} type={} batchSize={}",
                providerKind, type, batchSize, ex);
    }

    private boolean skipIsolated() {
        return properties.isTenantIsolation() && TenantContext.getTenantId() == null;
    }

    private @Nullable String readCache(TransCacheKey key) {
        if (cache == null) {
            return null;
        }
        return cache.get(key);
    }

    private void writeCache(TransCacheKey key, String label) {
        if (cache == null || label == null) {
            return;
        }
        cache.put(key, label);
    }

    private static Set<String> collectValues(List<TransWork> works) {
        Set<String> values = new LinkedHashSet<>();
        for (TransWork work : works) {
            values.addAll(work.sourceValues);
        }
        return values;
    }

    private static List<List<String>> partition(Collection<String> values, int maxSize) {
        int size = Math.max(maxSize, 1);
        List<List<String>> parts = new ArrayList<>();
        List<String> current = new ArrayList<>();
        for (String value : values) {
            current.add(value);
            if (current.size() >= size) {
                parts.add(current);
                current = new ArrayList<>();
            }
        }
        if (!current.isEmpty()) {
            parts.add(current);
        }
        return parts;
    }

    private static void write(TransWork work, Object filled) throws IllegalAccessException {
        if (work.bean != null) {
            if (work.bean.getClass().isRecord() || work.targetField == null) {
                return;
            }
            work.targetField.set(work.bean, filled);
            return;
        }
        if (work.row != null && work.targetKey != null) {
            work.row.put(work.targetKey, filled);
        }
    }

    private static String targetName(TransWork work) {
        if (work.targetField != null) {
            return work.targetField.getName();
        }
        return work.targetKey == null ? "?" : work.targetKey;
    }

    private static boolean isTranslateClass(Class<?> clazz) {
        return clazz.getAnnotation(Translate.class) != null;
    }

    private static boolean isJdkClass(Class<?> clazz) {
        String name = clazz.getName();
        return name.startsWith(JDK_PREFIX_JAVA) || name.startsWith(JDK_PREFIX_JDK);
    }

    private static Map<String, DisplayNameProvider> registerNames(@Nullable List<DisplayNameProvider> providers) {
        if (providers == null || providers.isEmpty()) {
            return Map.of();
        }
        Map<String, DisplayNameProvider> registry = new LinkedHashMap<>();
        for (DisplayNameProvider provider : providers) {
            if (provider == null) {
                continue;
            }
            String type = provider.type();
            if (type == null || type.isBlank()) {
                throw new FrameworkException(TransReason.TRANS_PROVIDER_TYPE_CONFLICT, "展示名 Provider 的 type 为空");
            }
            DisplayNameProvider previous = registry.putIfAbsent(type, provider);
            if (previous != null) {
                throw new FrameworkException(TransReason.TRANS_PROVIDER_TYPE_CONFLICT, "展示名 Provider 类型重复: " + type);
            }
        }
        return Map.copyOf(registry);
    }

    private enum Route {
        DICT, NAME, ENUM, INLINE
    }

    private record TransWork(
            @Nullable Object bean,
            @Nullable Map<String, Object> row,
            @Nullable Field targetField,
            @Nullable String targetKey,
            List<String> sourceValues,
            Route route,
            String dictType,
            String nameType,
            @Nullable Class<? extends Enum<?>> enumClass,
            @Nullable Map<String, String> inlineLabels,
            String joinSeparator,
            String maskType,
            boolean collectionTarget) {

        private static TransWork forBean(Object bean, TransFieldMeta meta, List<String> values,
                                          @Nullable Class<? extends Enum<?>> enumClass) {
            Route route;
            String dictType = "";
            String nameType = "";
            if (meta.isEnumRoute()) {
                route = Route.ENUM;
            } else if (meta.isDict()) {
                route = Route.DICT;
                dictType = meta.dictType();
            } else {
                route = Route.NAME;
                nameType = meta.type();
            }
            boolean collection = Collection.class.isAssignableFrom(meta.targetField().getType());
            return new TransWork(bean, null, meta.targetField(), null, values, route, dictType, nameType,
                    enumClass, null, meta.joinSeparator(), meta.maskType(), collection);
        }

        private static TransWork forRow(Map<String, Object> row, TransFieldSpec spec, List<String> values) {
            Route route;
            String dictType = "";
            String nameType = "";
            if (spec.enumClass() != null) {
                route = Route.ENUM;
            } else if (spec.inlineLabels() != null) {
                route = Route.INLINE;
            } else if (spec.dictType() != null && !spec.dictType().isEmpty()) {
                route = Route.DICT;
                dictType = spec.dictType();
            } else {
                route = Route.NAME;
                nameType = spec.nameType() == null ? "" : spec.nameType();
            }
            return new TransWork(null, row, null, spec.target(), values, route, dictType, nameType,
                    spec.enumClass(), spec.inlineLabels(), spec.joinSeparator(), spec.maskType(), false);
        }
    }

    private static final class ExportSnapshot {
        private final Map<String, String> valueToLabel;
        private final Set<String> misses = ConcurrentHashMap.newKeySet();
        private final boolean complete;

        private ExportSnapshot(Map<String, String> valueToLabel) {
            this.valueToLabel = valueToLabel;
            this.complete = !valueToLabel.isEmpty();
        }
    }
}
