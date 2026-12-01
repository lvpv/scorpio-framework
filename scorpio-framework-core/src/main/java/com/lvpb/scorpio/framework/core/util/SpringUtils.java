package com.lvpb.scorpio.framework.core.util;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.env.Environment;

/**
 * Spring 容器静态门面。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class SpringUtils implements ApplicationContextAware {

    private static volatile ApplicationContext context;

    @Override
    public void setApplicationContext(@NonNull ApplicationContext applicationContext) throws BeansException {
        setContext(applicationContext);
    }

    @FrameworkInternal("仅 core 装配期调用")
    public static void setContext(@NonNull ApplicationContext applicationContext) {
        SpringUtils.context = applicationContext;
    }

    @FrameworkInternal("仅测试复位与框架生命周期")
    public static void clearContext() {
        SpringUtils.context = null;
    }

    public static boolean isReady() {
        return ObjectUtil.isNotNull(context);
    }

    public static <T> T getBean(@NonNull Class<T> type) {
        return requireContext().getBean(type);
    }

    public static <T> T getBean(@NonNull String name, @NonNull Class<T> type) {
        return requireContext().getBean(name, type);
    }

    public static void publishEvent(@Nullable Object event) {
        if (ObjectUtil.isNotNull(context) && ObjectUtil.isNotNull(event)) {
            context.publishEvent(event);
        }
    }

    public static Environment getEnvironment() {
        return requireContext().getEnvironment();
    }

    private static ApplicationContext requireContext() {
        ApplicationContext ctx = context;
        if (ObjectUtil.isNull(ctx)) {
            throw new IllegalStateException("Spring 容器未就绪：SpringUtils 在非 Spring 环境下不可用");
        }
        return ctx;
    }
}
