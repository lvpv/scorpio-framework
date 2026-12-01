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
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 日志脱敏器（39 号 Q3——三层规则纯函数）。
 *
 * <p><b>三层</b>：层 1 字段名黑名单（十三字段值替换 {@code ***} 定长——
 * <b>未标注字段的零配置兜底</b>：漏配注解也不泄密码；<b>层间优先级</b>
 * [显式优于隐式]：@LogMask 显式声明优先按注解规则脱敏，黑名单只兜
 * 未声明者）+ 层 2 @LogMask 注解（字段级细粒度——
 * crypto 规则族映射）+ 层 3 结构处理（截断+标记/JsonUtils 统一序列化
 * [Jackson 3——修 forge fastjson2 病灶]）。<b>Header 黑名单</b>
 * （Authorization/Cookie/Set-Cookie）由调用方保证永不采集——本类兜底
 * Map 键命中同样替换（无条件红线——注解也不可越过）。</p>
 *
 * @author lvpb
 */
public final class LogMasker {

    /**
     * 黑名单字段集（构建期统一小写——isSensitiveName 以小写比对；
     * 批 6 测试暴露批 2 既有 bug：Set.of 原样存驼峰键，contains("idcard")
     * 恒 false——六个驼峰黑名单字段全部失效[测试暴露而非编译验证]）
     */
    private static final Set<String> SENSITIVE = Arrays.stream(LogConstants.SENSITIVE_FIELDS)
            .map(field -> field.toLowerCase(Locale.ROOT))
            .collect(Collectors.toUnmodifiableSet());

    /**
     * @LogMask 字段反射缓存（类→已解析脱敏字段集——同 Class 只解析一次）
     */
    private static final Map<Class<?>, Map<String, MaskType>> MASK_CACHE =
            new ConcurrentHashMap<>();

    private LogMasker() {
    }

    /**
     * 脱敏对象（递归归一——Map/Collection 递归遍历，POJO 反射转 Map；
     * 注解优先黑名单兜底在同一遍历内完成，不再双重处理）。
     *
     * @param value      任意对象（Map/List/POJO）
     * @param properties 配置面（max-text-length）
     * @return 脱敏+截断后的 JSON 串（null 输入返回 null——红线：无内容即无记录）
     */
    public static String mask(@Nullable Object value, ScorpioLogProperties properties) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        String json = JsonUtils.toJson(normalize(value));
        return truncate(json, properties.getMask().getMaxTextLength());
    }

    /**
     * 递归归一（Map 键黑名单替换+值递归 / Collection 元素递归 /
     * POJO 字段[注解优先+黑名单兜底]+字段值递归）。
     */
    private static Object normalize(Object value) {
        if (ObjectUtil.isNull(value)) {
            return null;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if (isSensitiveName(key)) {
                    result.put(key, LogConstants.MASK_TEXT);
                } else {
                    result.put(key, normalize(entry.getValue()));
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
        return normalizePojo(value);
    }

    /**
     * POJO 归一（反射逐层取字段——@LogMask 注解优先[显式优于隐式：字段名撞
     * 黑名单但业务声明了注解规则则按注解]，未注解的黑名单字段名全遮）
     * + 字段值递归（嵌套 Map/List/POJO 同规则）。
     */
    private static Object normalizePojo(Object value) {
        Map<String, Object> map = new LinkedHashMap<>();
        Class<?> clazz = value.getClass();
        Map<String, MaskType> maskFields = MASK_CACHE.computeIfAbsent(clazz, c -> {
            Map<String, MaskType> fields = new LinkedHashMap<>();
            for (Field field : c.getDeclaredFields()) {
                LogMask mask = field.getAnnotation(LogMask.class);
                if (ObjectUtil.isNotNull(mask)) {
                    field.setAccessible(true);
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
                    if (maskFields.containsKey(field.getName()) && ObjectUtil.isNotNull(fieldValue)
                            && fieldValue instanceof String text) {
                        // 层 2 优先（显式优于隐式——@LogMask 声明业务知情，按注解规则脱敏）
                        map.put(field.getName(), applyMaskType(maskFields.get(field.getName()), text));
                    } else if (isSensitiveName(field.getName())) {
                        // 层 1 兜底（未标注的黑名单字段名——全遮不猜值）
                        map.put(field.getName(), LogConstants.MASK_TEXT);
                    } else {
                        map.put(field.getName(), normalize(fieldValue));
                    }
                } catch (IllegalAccessException e) {
                    // 反射失败字段跳过（脱敏尽力而为——不炸采集）
                }
            }
            current = current.getSuperclass();
        }
        return map;
    }

    /**
     * 层 2 类型规则（{@link StrUtil#hide} 等长星——对齐 crypto 规则族语义零分叉：
     * PHONE 前 3 后 4 / EMAIL 首字符后至@ / ID_CARD 与 BANK_CARD 前 6 后 4 /
     * NAME 首字符后全部）。<b>与 crypto 的红线差异</b>：crypto 门槛不足
     * 原样返回（业务展示语义），log 侧门槛不足返回 {@code ***}
     * （审计红线——格式异常宁可全遮不泄原值）。
     *
     * @param type 注解类型
     * @param text 原文
     * @return 脱敏值（等长星形态）
     */
    private static String applyMaskType(MaskType type, String text) {
        return switch (type) {
            case PHONE -> text.length() >= 7
                    ? StrUtil.hide(text, 3, text.length() - 4) : LogConstants.MASK_TEXT;
            case EMAIL -> {
                int at = text.indexOf('@');
                yield at > 0 ? StrUtil.hide(text, 1, at) : LogConstants.MASK_TEXT;
            }
            case ID_CARD -> text.length() >= 10
                    ? StrUtil.hide(text, 6, text.length() - 4) : LogConstants.MASK_TEXT;
            case BANK_CARD -> text.length() >= 10
                    ? StrUtil.hide(text, 6, text.length() - 4) : LogConstants.MASK_TEXT;
            case NAME -> text.length() >= 2
                    ? StrUtil.hide(text, 1, text.length()) : LogConstants.MASK_TEXT;
            case CUSTOM -> LogConstants.MASK_TEXT;
        };
    }

    /**
     * 敏感名判定（黑名单 + Header 黑名单兜底——小写比对；连字符归一：
     * "setCookie" 与 "Set-Cookie" 同为 setcookie）。
     */
    private static boolean isSensitiveName(String name) {
        if (StrUtil.isBlank(name)) {
            return false;
        }
        String lower = name.toLowerCase(java.util.Locale.ROOT).replace("-", "");
        if (SENSITIVE.contains(lower)) {
            return true;
        }
        for (String header : LogConstants.FORBIDDEN_HEADERS) {
            if (lower.equals(header.toLowerCase(java.util.Locale.ROOT).replace("-", ""))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 截断（超限截断+标记——层 3 结构处理）。
     */
    private static String truncate(String text, int maxLength) {
        if (ObjectUtil.isNull(text) || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + LogConstants.TRUNCATED_SUFFIX;
    }
}
