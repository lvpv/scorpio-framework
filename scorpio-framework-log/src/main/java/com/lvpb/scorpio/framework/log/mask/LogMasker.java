package com.lvpb.scorpio.framework.log.mask;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.log.annotation.LogMask;
import com.lvpb.scorpio.framework.log.annotation.MaskType;
import com.lvpb.scorpio.framework.log.config.ScorpioLogProperties;
import com.lvpb.scorpio.framework.log.constant.LogConstants;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.InaccessibleObjectException;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 日志脱敏器（39 号 Q3——三层规则）。
 *
 * <p><b>三层</b>：层 1 字段名黑名单（密码/token 等全遮 {@code ***}）+
 * 层 1.5 字段名约定（mobile/email 等）+ 层 2 {@code @LogMask}；
 * 部分脱敏规则统一委托 <b>crypto {@code DesensitizeService}</b>（框架复用纪律），
 * crypto 缺席时部分脱敏降级为全遮（审计红线不泄原文）。层 3 截断。</p>
 *
 * @author lvpb
 */
public final class LogMasker {

    private static final Set<String> SENSITIVE = Arrays.stream(LogConstants.SENSITIVE_FIELDS)
            .map(field -> field.toLowerCase(Locale.ROOT))
            .collect(Collectors.toUnmodifiableSet());

    /**
     * 字段名 → MaskType（mobile/phone/email…——Map 快照与未注解 POJO 共用）
     */
    private static final Map<String, MaskType> NAME_MASK_TYPES;

    static {
        Map<String, MaskType> types = new LinkedHashMap<>();
        for (String[] pair : LogConstants.PARTIAL_MASK_FIELDS) {
            types.put(pair[0].toLowerCase(Locale.ROOT), switch (pair[1].toUpperCase(Locale.ROOT)) {
                case "PHONE" -> MaskType.PHONE;
                case "EMAIL" -> MaskType.EMAIL;
                case "ID_CARD" -> MaskType.ID_CARD;
                case "BANK_CARD" -> MaskType.BANK_CARD;
                case "NAME" -> MaskType.NAME;
                default -> MaskType.CUSTOM;
            });
        }
        NAME_MASK_TYPES = Map.copyOf(types);
    }

    private static final Map<Class<?>, Map<String, MaskType>> MASK_CACHE =
            new ConcurrentHashMap<>();

    /**
     * crypto DesensitizeService 运行时绑定（反射调用——log 可在 crypto 缺席时加载）
     */
    private static volatile @Nullable Object desensitizeService;

    private static volatile @Nullable Method desensitizeMethod;

    private LogMasker() {
    }

    /**
     * 绑定 crypto 脱敏门面（由 log AutoConfiguration 在单例就绪后注入；可传 null 解绑）。
     *
     * @param service {@code DesensitizeService} 实例或 null
     */
    public static void bindDesensitize(@Nullable Object service) {
        desensitizeService = service;
        desensitizeMethod = null;
        if (ObjectUtil.isNull(service)) {
            return;
        }
        try {
            desensitizeMethod = service.getClass().getMethod("desensitize", String.class, String.class);
        } catch (NoSuchMethodException ex) {
            desensitizeService = null;
        }
    }

    /**
     * 是否已绑定 crypto 脱敏门面。
     *
     * @return true 已绑定
     */
    public static boolean isDesensitizeBound() {
        return ObjectUtil.isNotNull(desensitizeService) && ObjectUtil.isNotNull(desensitizeMethod);
    }

    /**
     * 脱敏对象（递归归一后 JSON + 截断）。
     *
     * @param value      任意对象
     * @param properties 配置面
     * @return 脱敏 JSON；null 输入返回 null
     */
    public static String mask(@Nullable Object value, ScorpioLogProperties properties) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        String json = JsonUtils.toJson(normalize(value));
        return truncate(json, properties.getMask().getMaxTextLength());
    }

    private static Object normalize(Object value) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                Object entryValue = entry.getValue();
                MaskType byName = resolveNameMaskType(key);
                if (ObjectUtil.isNotNull(byName) && entryValue instanceof String text) {
                    result.put(key, applyMaskType(byName, text));
                } else if (isSensitiveName(key)) {
                    result.put(key, LogConstants.MASK_TEXT);
                } else {
                    result.put(key, normalize(entryValue));
                }
            }
            return result;
        }
        if (value instanceof Collection<?> collection) {
            return collection.stream().map(LogMasker::normalize).toList();
        }
        if (value instanceof String || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (isOpaquePayload(value)) {
            return "<" + value.getClass().getSimpleName() + ">";
        }
        return normalizePojo(value);
    }

    /**
     * Multipart/流/文件等不可反射展开——JDK 21 下 setAccessible 会炸模块边界。
     */
    private static boolean isOpaquePayload(Object value) {
        if (value instanceof byte[] || value instanceof java.io.InputStream
                || value instanceof java.io.OutputStream || value instanceof java.io.Reader
                || value instanceof java.io.Writer || value instanceof java.io.File
                || value instanceof java.nio.file.Path) {
            return true;
        }
        String name = value.getClass().getName();
        return name.startsWith("org.springframework.web.multipart.")
                || name.startsWith("org.springframework.core.io.")
                || name.startsWith("jakarta.servlet.")
                || name.startsWith("javax.servlet.");
    }

    private static Object normalizePojo(Object value) {
        Map<String, Object> map = new LinkedHashMap<>();
        Class<?> clazz = value.getClass();
        Map<String, MaskType> maskFields = MASK_CACHE.computeIfAbsent(clazz, c -> {
            Map<String, MaskType> fields = new LinkedHashMap<>();
            for (Field field : c.getDeclaredFields()) {
                LogMask mask = field.getAnnotation(LogMask.class);
                if (ObjectUtil.isNotNull(mask)) {
                    fields.put(field.getName(), mask.value());
                }
            }
            return fields;
        });
        Class<?> current = clazz;
        Set<String> seen = new HashSet<>();
        while (ObjectUtil.isNotNull(current) && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())
                        || !seen.add(field.getName())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object fieldValue = field.get(value);
                    if (ObjectUtil.isNotNull(fieldValue) && isOpaquePayload(fieldValue)) {
                        map.put(field.getName(), "<" + fieldValue.getClass().getSimpleName() + ">");
                        continue;
                    }
                    MaskType byFieldName = resolveNameMaskType(field.getName());
                    if (maskFields.containsKey(field.getName()) && fieldValue instanceof String text) {
                        map.put(field.getName(), applyMaskType(maskFields.get(field.getName()), text));
                    } else if (ObjectUtil.isNotNull(byFieldName) && fieldValue instanceof String text) {
                        map.put(field.getName(), applyMaskType(byFieldName, text));
                    } else if (isSensitiveName(field.getName())) {
                        map.put(field.getName(), LogConstants.MASK_TEXT);
                    } else {
                        map.put(field.getName(), normalize(fieldValue));
                    }
                } catch (IllegalAccessException | InaccessibleObjectException ignored) {
                    // 脱敏尽力而为（含 JDK 模块不可访问字段）
                }
            }
            current = current.getSuperclass();
        }
        return map;
    }

    /**
     * 部分脱敏：优先 crypto {@code DesensitizeService}；缺席或失败 → {@code ***}.
     * crypto 门槛不足原样返回时，审计侧仍全遮（不泄原文）。
     */
    private static String applyMaskType(MaskType type, String text) {
        if (StrUtil.isBlank(text)) {
            return text;
        }
        String masked = invokeCrypto(type.name(), text);
        if (ObjectUtil.isNull(masked)) {
            return LogConstants.MASK_TEXT;
        }
        if (masked.equals(text)) {
            // 审计红线：crypto 展示语义原样返回时，日志侧不落明文
            return LogConstants.MASK_TEXT;
        }
        return masked;
    }

    private static @Nullable String invokeCrypto(String type, String text) {
        Object service = desensitizeService;
        Method method = desensitizeMethod;
        if (ObjectUtil.isNull(service) || ObjectUtil.isNull(method)) {
            return null;
        }
        try {
            Object result = method.invoke(service, type, text);
            return Optional.ofNullable(result).map(String::valueOf).orElse(null);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    private static @Nullable MaskType resolveNameMaskType(String name) {
        if (StrUtil.isBlank(name)) {
            return null;
        }
        return NAME_MASK_TYPES.get(name.toLowerCase(Locale.ROOT).replace("-", "").replace("_", ""));
    }

    private static boolean isSensitiveName(String name) {
        if (StrUtil.isBlank(name)) {
            return false;
        }
        String lower = name.toLowerCase(Locale.ROOT).replace("-", "");
        if (SENSITIVE.contains(lower)) {
            return true;
        }
        for (String header : LogConstants.FORBIDDEN_HEADERS) {
            if (lower.equals(header.toLowerCase(Locale.ROOT).replace("-", ""))) {
                return true;
            }
        }
        return false;
    }

    private static String truncate(String text, int maxLength) {
        if (ObjectUtil.isNull(text) || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + LogConstants.TRUNCATED_SUFFIX;
    }
}
