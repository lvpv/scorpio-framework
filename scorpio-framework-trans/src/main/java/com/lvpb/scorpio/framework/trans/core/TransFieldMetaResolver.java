package com.lvpb.scorpio.framework.trans.core;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.trans.exception.TransReason;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.trans.annotation.TranslateField;
import com.lvpb.scorpio.framework.trans.constant.TransConstants;
import lombok.extern.slf4j.Slf4j;

import java.lang.reflect.Field;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 翻译字段元数据 + 反射缓存（33 号 Q4 第②步——性能生命线）。
 *
 * <p><b>缓存语义</b>：Class → 字段元数据清单，同一 Class 只解析一次
 * （反射解析 Field+注解+推导 target 的开销只付首次，后续零反射开销只剩
 * Field.get/set）。沿继承链收父类字段（免疫 forge 问题 4）。</p>
 *
 * <p><b>target 有限剥离规则</b>（Q2 方案 C——用户裁决）：显式 target 优先；
 * 未指定时末尾 {@code Id}/{@code Code}（区分大小写精确后缀）剥后缀加
 * Name（{@code deptId→deptName}），其他追加 Name（{@code status→statusName}）；
 * {@code Type} 不进规则（{@code userType→userName} 是错的——歧义大）。
 * 推导目标字段不存在 warn+静默跳过（猜错的表现是安全的——不炸不静默错填，
 * 使用者显式指定修正）。</p>
 *
 * <p><b>fail-fast 校验</b>（元数据解析期非运行期）：dictType 与 type
 * 同时配置抛配置冲突（Q2 二选一）；两者都空也是冲突（没有数据源）。</p>
 *
 * @author lvpb
 */
@Slf4j
public final class TransFieldMetaResolver {

    /**
     * 翻译字段元数据缓存（P1-26 修复：ClassValue 弱关联——此前 ConcurrentHashMap
     * 强持 Class 键，插件子上下文的 VO 类一旦被解析，插件卸载/升级后旧 Class
     * 及整个 PluginClassLoader 经静态缓存永久可达[ClassLoader 泄漏叠加]；
     * ClassValue 由 JVM 随类卸载自动回收，零泄漏且 get 即 computeIfAbsent）
     */
    private static final ClassValue<List<TransFieldMeta>> META_CACHE = new ClassValue<>() {
        @Override
        protected List<TransFieldMeta> computeValue(Class<?> type) {
            return doResolve(type);
        }
    };

    private TransFieldMetaResolver() {
    }

    /**
     * 解析类翻译字段元数据（缓存优先——同 Class 只解析一次）。
     *
     * @param clazz 目标类（须可变 class——record 返回空清单）
     * @return 翻译字段元数据清单（无 @TranslateField 字段时为空）
     */
    public static List<TransFieldMeta> resolve(Class<?> clazz) {
        if (clazz.isRecord()) {
            // record 明确不翻译（Q2——不可变对象 Field.set 必炸；静默跳过）
            return List.of();
        }
        return META_CACHE.get(clazz);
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

    private static TransFieldMeta buildMeta(Class<?> root, Field sourceField,
                                            TranslateField annotation) {
        boolean hasDict = !annotation.dictType().isEmpty();
        boolean hasType = !annotation.type().isEmpty();
        if (hasDict && hasType) {
            // Q2 fail-fast：二选一（元数据解析期暴露非运行期）
            throw new FrameworkException(
                    TransReason.TRANS_FIELD_CONFIG_CONFLICT);
        }
        // 枚举链路（Q3 内建）：源字段本身是 Enum 或集合元素是 Enum 且未配数据源时
        // 自动走枚举翻译（约定优于配置——免 enumClass 参数；评审 P1-1 修复：
        // List<UserType> 字段声明类型非 Enum——经 getGenericType 取集合元素类型判定，
        // Q2 裁决"集合元素逐个翻译"覆盖此场景）
        boolean enumRoute = !hasDict && !hasType && isEnumTyped(sourceField);
        if (!hasDict && !hasType && !enumRoute) {
            throw new FrameworkException(
                    TransReason.TRANS_FIELD_CONFIG_CONFLICT);
        }
        String targetName = annotation.target().isEmpty()
                ? deriveTarget(sourceField.getName()) : annotation.target();
        Field targetField = findField(root, targetName);
        if (ObjectUtil.isNull(targetField)) {
            // 推导猜错是安全的：warn+该字段不翻（使用者显式指定 target 修正）
            log.warn("[scorpio][trans] 翻译目标字段不存在（跳过该字段）: {}.{} → {}",
                    root.getSimpleName(), sourceField.getName(), targetName);
            return null;
        }
        sourceField.setAccessible(true);
        targetField.setAccessible(true);
        return new TransFieldMeta(sourceField, targetField, annotation.dictType(),
                annotation.type(), targetName, annotation.joinSeparator(),
                annotation.maskType(), annotation.permissionCode());
    }

    /**
     * target 有限剥离推导（Q2 方案 C——Id/Code 剥后缀，其他追加）。
     * 公开纯函数：规则即文档（测试与使用方预览推导结果用）。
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

    /**
     * 枚举类型判定（字段本身是 Enum 或集合的元素类型是 Enum）。
     *
     * <p>泛型擦除下 {@code List<UserType>} 的声明类型是 List——经
     * {@link Field#getGenericType()} 取实际类型参数判定（编译期声明的
     * 泛型信息在 Field 上保留）。单泛型参数容器（List/Set）的元素为
     * Enum 即枚举链路；Map 双参数不判（key/value 语义不明——值层
     * translateEnum 逐元素 labelOfValue 自适应）。</p>
     *
     * @param field 字段
     * @return true 枚举链路适用
     */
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
     * 翻译字段元数据（解析产物——字段反射与注解语义的合成）。
     *
     * @param sourceField    源字段反射（值来源）
     * @param targetField    目标字段反射（回填位）
     * @param dictType       字典类型（字典场景——与 type 二选一）
     * @param type           展示名类型（关联表场景）
     * @param targetName     目标字段名（解析后——显式或推导）
     * @param joinSeparator  多值分隔符（空=单值）
     * @param maskType       脱敏类型（空=不脱敏——Q6）
     * @param permissionCode 权限码（空=不校验——Q6）
     */
    public record TransFieldMeta(
            Field sourceField,
            Field targetField,
            String dictType,
            String type,
            String targetName,
            String joinSeparator,
            String maskType,
            String permissionCode) {

        /**
         * 是否字典场景。
         *
         * @return true 字典
         */
        public boolean isDict() {
            return !dictType.isEmpty();
        }

        /**
         * 是否枚举链路（无数据源配置且源字段是 Enum 类型——扫描期直译不进批查）。
         *
         * @return true 枚举
         */
        public boolean isEnumRoute() {
            return dictType.isEmpty() && type.isEmpty();
        }
    }
}
