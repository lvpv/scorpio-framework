package com.lvpb.scorpio.framework.job.registry;

import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.JobHandlerAnnotation;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.framework.Advised;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import java.beans.Introspector;
import java.util.Objects;

/**
 * 处理器登记名：注解 &gt; {@link JobHandler#code()} &gt; Spring Bean 名 / 类名首字母小写。
 *
 * @author lvpb
 * @since 2026-12-14
 */
public final class JobHandlerNames {

    private JobHandlerNames() {
    }

    /**
     * @param handler  处理器
     * @param beanName Spring Bean 名；匿名/纯 new 可空
     * @return 登记 code
     */
    public static String resolve(JobHandler handler, @Nullable String beanName) {
        Class<?> type = userClass(handler);
        JobHandlerAnnotation annotation = type.getAnnotation(JobHandlerAnnotation.class);
        if (Objects.nonNull(annotation) && (StringUtils.hasText(annotation.value()))) {
            return annotation.value().trim();
        }
        String explicit = handler.code();
        if ((StringUtils.hasText(explicit))) {
            return explicit.trim();
        }
        if ((StringUtils.hasText(beanName)) && !beanName.contains("$")) {
            return beanName;
        }
        String simple = type.getSimpleName();
        if ((!StringUtils.hasText(simple)) || simple.contains("$")) {
            throw new IllegalStateException("无法解析 JobHandler 名称: " + type.getName());
        }
        return Introspector.decapitalize(simple);
    }

    static Class<?> userClass(Object bean) {
        if (bean instanceof Advised advised) {
            Class<?> target = advised.getTargetClass();
            if (Objects.nonNull(target)) {
                return ClassUtils.getUserClass(target);
            }
        }
        return ClassUtils.getUserClass(bean);
    }
}
