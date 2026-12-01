package com.lvpb.scorpio.framework.core.event;

import cn.hutool.core.lang.ClassScanner;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Modifier;
import java.util.*;

/**
 * 领域事件注册器（静态工具，Q-F1-15）
 *
 * <p>职责：①注解解析（eventType/eventVersion）②单类校验（注解存在且类型码非空）
 * ③类集合查重（类型码全局唯一）④按基准类扫描包内全部事件类。</p>
 *
 * <p>扫描调用的时机在 mq 装配期（模块启动校验），本类只提供工具。</p>
 *
 * @author lvpb
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DomainEventRegistry {

    /**
     * 解析事件类型码（@DomainEventType.value）。
     *
     * @param eventType 事件类
     * @return 类型码；未标注注解时 null（是否允许由 validate/发布链路裁决）
     */
    public static @Nullable String resolveEventType(@NonNull Class<? extends DomainEvent> eventType) {
        return Optional.ofNullable(eventType.getAnnotation(DomainEventType.class))
                .map(DomainEventType::value)
                .orElse(null);
    }

    /**
     * 解析事件结构版本（@DomainEventVersion.value）。
     *
     * @param eventType 事件类
     * @return 版本；未标注注解时按缺省 1
     */
    public static Integer resolveEventVersion(@NonNull Class<? extends DomainEvent> eventType) {
        return Optional.ofNullable(eventType.getAnnotation(DomainEventVersion.class))
                .map(DomainEventVersion::value)
                .orElse(1);
    }

    /**
     * 校验单个事件类契约：@DomainEventType 存在且类型码非空，否则抛异常。
     *
     * @param eventType 事件类
     */
    public static void validate(@NonNull Class<? extends DomainEvent> eventType) {
        if (ObjectUtil.isNull(eventType.getAnnotation(DomainEventType.class))
                || StrUtil.isBlank(resolveEventType(eventType))) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM,
                    "事件类缺少 @DomainEventType 注解或类型码为空: " + eventType.getName(), null);
        }
    }

    /**
     * 查重：类型码全局唯一，重复即抛异常（mq 装配期调用）。
     *
     * @param eventTypes 待查重的事件类集合
     */
    public static void validateUnique(@NonNull Collection<Class<? extends DomainEvent>> eventTypes) {
        Map<String, Class<? extends DomainEvent>> seen = new LinkedHashMap<>();
        for (Class<? extends DomainEvent> type : eventTypes) {
            String typeCode = resolveEventType(type);
            if (ObjectUtil.isNull(typeCode)) {
                continue; // 缺注解的事件由 validate 单独裁决，查重只管撞码
            }
            Class<? extends DomainEvent> prev = seen.put(typeCode, type);
            if (ObjectUtil.isNotNull(prev)) {
                throw new BusinessException(CoreExceptionCode.INVALID_PARAM,
                        "事件类型码重复: '" + typeCode + "' 同时被 " + prev.getName()
                                + " 与 " + type.getName() + " 使用", null);
            }
        }
    }

    /**
     * 按基准类扫描其所在包下的全部领域事件类（非抽象 DomainEvent 子类），
     * 逐类校验注解契约并查重，返回 类型码 → 事件类 映射。
     *
     * <p>TODO(性能)：全类路径扫描仅在 mq 装配期执行一次，运行期不调用。</p>
     *
     * @param baseClasses 基准类（以其所在包为扫描范围）
     * @return 类型码 → 事件类（LinkedHashMap 保持扫描顺序）
     */
    public static Map<String, Class<? extends DomainEvent>> scan(Class<?>... baseClasses) {
        List<Class<? extends DomainEvent>> found = new ArrayList<>();
        for (Class<?> baseClass : baseClasses) {
            Set<Class<?>> classes = ClassScanner.scanPackage(baseClass.getPackageName(),
                    type -> DomainEvent.class.isAssignableFrom(type)
                            && !type.isInterface()
                            && !Modifier.isAbstract(type.getModifiers()));
            for (Class<?> type : classes) {
                @SuppressWarnings("unchecked")
                Class<? extends DomainEvent> eventType = (Class<? extends DomainEvent>) type;
                validate(eventType);
                found.add(eventType);
            }
        }
        validateUnique(found);
        Map<String, Class<? extends DomainEvent>> registry = new LinkedHashMap<>();
        for (Class<? extends DomainEvent> type : found) {
            registry.put(resolveEventType(type), type);
        }
        return registry;
    }
}
