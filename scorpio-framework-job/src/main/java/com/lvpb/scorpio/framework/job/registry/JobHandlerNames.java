package com.lvpb.scorpio.framework.job.registry;

import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.JobHandlerAnnotation;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.framework.Advised;
import org.springframework.util.ClassUtils;

import java.beans.Introspector;

/**
 * 处理器登记名：注解 &gt; {@link JobHandler#code()} &gt; Spring Bean 名 / 类名首字母小写。
 *
 * @author lvpb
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
        if (annotation != null && (annotation.value() != null && !annotation.value().isBlank())) {
            return annotation.value().trim();
        }
        String explicit = handler.code();
        if ((explicit != null && !explicit.isBlank())) {
            return explicit.trim();
        }
        if ((beanName != null && !beanName.isBlank()) && !beanName.contains("$")) {
            return beanName;
        }
        String simple = type.getSimpleName();
        if ((simple == null || simple.isBlank()) || simple.contains("$")) {
            throw new IllegalStateException("无法解析 JobHandler 名称: " + type.getName());
        }
        return Introspector.decapitalize(simple);
    }

    static Class<?> userClass(Object bean) {
        if (bean instanceof Advised advised) {
            Class<?> target = advised.getTargetClass();
            if (target != null) {
                return ClassUtils.getUserClass(target);
            }
        }
        return ClassUtils.getUserClass(bean);
    }
}
