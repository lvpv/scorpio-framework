package com.lvpb.scorpio.framework.core.event;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 领域事件版本注解（事件结构演进标识，消费端按版本兼容处理）
 *
 * <p>标注在 {@link DomainEvent} 子类上；缺省视为 1。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DomainEventVersion {

    /**
     * 事件结构版本号（从 1 开始递增）
     *
     * @return 版本号
     */
    int value() default 1;
}
