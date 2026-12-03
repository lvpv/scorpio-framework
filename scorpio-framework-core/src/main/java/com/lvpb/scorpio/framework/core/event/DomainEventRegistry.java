package com.lvpb.scorpio.framework.core.event;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 领域事件注册辅助：注解解析与契约校验。
 *
 * <p>包扫描装配由 mq 自行实现（与 LOCAL 无注解合法跳过策略一致），本类不再提供 scan。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DomainEventRegistry {

    /**
     * 解析事件类型码（@DomainEventType.value）。
     *
     * @param eventType 事件类
     * @return 类型码；未标注时 null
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
     * @return 版本；未标注时缺省 1
     */
    public static Integer resolveEventVersion(@NonNull Class<? extends DomainEvent> eventType) {
        return Optional.ofNullable(eventType.getAnnotation(DomainEventVersion.class))
                .map(DomainEventVersion::value)
                .orElse(1);
    }

    /**
     * 校验单个事件类：必须有非空 {@link DomainEventType}。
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
     * 查重：类型码全局唯一。
     *
     * @param eventTypes 待查重事件类
     */
    public static void validateUnique(@NonNull Collection<Class<? extends DomainEvent>> eventTypes) {
        Map<String, Class<? extends DomainEvent>> seen = new LinkedHashMap<>();
        for (Class<? extends DomainEvent> type : eventTypes) {
            String typeCode = resolveEventType(type);
            if (ObjectUtil.isNull(typeCode)) {
                continue;
            }
            Class<? extends DomainEvent> prev = seen.put(typeCode, type);
            if (ObjectUtil.isNotNull(prev)) {
                throw new BusinessException(CoreExceptionCode.INVALID_PARAM,
                        "事件类型码重复: '" + typeCode + "' 同时被 " + prev.getName()
                                + " 与 " + type.getName() + " 使用", null);
            }
        }
    }
}
