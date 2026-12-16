package com.lvpb.scorpio.framework.trans.core;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.trans.annotation.TranslateField;
import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

/**
 * 翻译字段元数据。显式 target 优先；末尾 Id/Code 剥掉加 Name；其余追加 Name。
 * 未知值策略不做字段级覆盖。
 *
 * @author lvpb
 */
@Slf4j
public final class TransFieldMetaResolver {

    private static final ClassValue<List<TransFieldMeta>> META_CACHE = new ClassValue<>() {
        @Override
        protected List<TransFieldMeta> computeValue(Class<?> type) {
            return doResolve(type);
        }
    };

    private TransFieldMetaResolver() {
    }

    /**
     * 解析类上的翻译字段。record 返回空清单，由调用方 warn 后跳过。
     *
     * @param clazz 目标类
     * @return 字段元数据
     */
    public static List<TransFieldMeta> resolve(Class<?> clazz) {
        if (clazz.isRecord()) {
            return List.of();
        }
        return META_CACHE.get(clazz);
    }

    /**
     * 目标字段名推导。
     *
     * @param fieldName 源字段名
     * @return 目标字段名
     */
    public static String deriveTarget(String fieldName) {
        if (fieldName.endsWith(TransConstants.STRIP_SUFFIX_ID)
                && fieldName.length() > TransConstants.STRIP_SUFFIX_ID.length()) {
            return fieldName.substring(0, fieldName.length() - TransConstants.STRIP_SUFFIX_ID.length())
                    + TransConstants.TARGET_SUFFIX;
        }
        if (fieldName.endsWith(TransConstants.STRIP_SUFFIX_CODE)
                && fieldName.length() > TransConstants.STRIP_SUFFIX_CODE.length()) {
            return fieldName.substring(0, fieldName.length() - TransConstants.STRIP_SUFFIX_CODE.length())
                    + TransConstants.TARGET_SUFFIX;
        }
        return fieldName + TransConstants.TARGET_SUFFIX;
    }

    private static List<TransFieldMeta> doResolve(Class<?> clazz) {
        List<TransFieldMeta> metas = new ArrayList<>();
        Class<?> current = clazz;
        while (ObjectUtil.isNotNull(current) && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                TranslateField annotation = field.getAnnotation(TranslateField.class);
                if (ObjectUtil.isNull(annotation)) {
                    continue;
                }
                TransFieldMeta meta = buildMeta(clazz, field, annotation);
                if (ObjectUtil.isNotNull(meta)) {
                    metas.add(meta);
                }
            }
            current = current.getSuperclass();
        }
        return List.copyOf(metas);
    }

    private static TransFieldMeta buildMeta(Class<?> root, Field sourceField, TranslateField annotation) {
        boolean hasDict = !annotation.dictType().isEmpty();
        boolean hasType = !annotation.type().isEmpty();
        if (hasDict && hasType) {
            throw new FrameworkException(TransReason.TRANS_FIELD_CONFIG_CONFLICT);
        }
        boolean enumRoute = !hasDict && !hasType && isEnumTyped(sourceField);
        if (!hasDict && !hasType && !enumRoute) {
            throw new FrameworkException(TransReason.TRANS_FIELD_CONFIG_CONFLICT);
        }
        String targetName = annotation.target().isEmpty()
                ? deriveTarget(sourceField.getName()) : annotation.target();
        Field targetField = findField(root, targetName);
        if (ObjectUtil.isNull(targetField)) {
            log.warn("[scorpio][trans] 翻译目标字段不存在（跳过该字段）: {}.{} → {}",
                    root.getSimpleName(), sourceField.getName(), targetName);
            return null;
        }
        sourceField.setAccessible(true);
        targetField.setAccessible(true);
        return new TransFieldMeta(sourceField, targetField, annotation.dictType(),
                annotation.type(), targetName, annotation.joinSeparator(), annotation.maskType());
    }

    private static Field findField(Class<?> clazz, String name) {
        Class<?> current = clazz;
        while (ObjectUtil.isNotNull(current) && current != Object.class) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static boolean isEnumTyped(Field field) {
        if (field.getType().isEnum()) {
            return true;
        }
        Type genericType = field.getGenericType();
        if (genericType instanceof ParameterizedType parameterized) {
            Type[] arguments = parameterized.getActualTypeArguments();
            if (arguments.length == 1 && arguments[0] instanceof Class<?> elementClass) {
                return elementClass.isEnum();
            }
        }
        return false;
    }

    /**
     * 字段翻译元数据。
     *
     * @param sourceField   源字段
     * @param targetField   目标字段
     * @param dictType      字典类型
     * @param type          展示名类型
     * @param targetName    目标字段名
     * @param joinSeparator 多值分隔符
     * @param maskType      脱敏类型；空表示不脱敏
     */
    public record TransFieldMeta(
            Field sourceField,
            Field targetField,
            String dictType,
            String type,
            String targetName,
            String joinSeparator,
            String maskType) {

        /**
         * @return 是否字典列
         */
        public boolean isDict() {
            return !dictType.isEmpty();
        }

        /**
         * @return 是否枚举列（未配置字典或展示名，且源字段是枚举）
         */
        public boolean isEnumRoute() {
            return dictType.isEmpty() && type.isEmpty();
        }
    }
}
