package com.lvpb.scorpio.framework.core.event;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 领域事件类型码注解（事件身份的唯一标识，查重维度）
 *
 * <p>标注在 {@link DomainEvent} 子类上；类型码全局唯一，由
 * {@link DomainEventRegistry#validateUnique} 在 mq 装配期查重。</p>
 *
 * <p>推荐格式：{@code 业务域.聚合.动作}，如 {@code user.role.granted}。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DomainEventType {

    /**
     * 事件类型码（全局唯一）
     *
     * @return 类型码
     */
    String value();
}
