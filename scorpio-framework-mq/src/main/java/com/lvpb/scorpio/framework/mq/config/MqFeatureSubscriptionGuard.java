package com.lvpb.scorpio.framework.mq.config;

import com.lvpb.scorpio.framework.plugin.feature.CheckingFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGateChecker;
import com.lvpb.scorpio.framework.plugin.feature.RequiresFeature;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ApplicationListenerMethodAdapter;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.AbstractApplicationEventMulticaster;
import org.springframework.context.event.ApplicationEventMulticaster;
import org.springframework.core.Ordered;

import java.lang.reflect.Method;

/**
 * 启动完成后摘掉功能未开放的 {@code @EventListener}。没有门禁 Bean 时不改订阅。
 */
public class MqFeatureSubscriptionGuard implements ApplicationListener<ContextRefreshedEvent>, Ordered {

    private final ApplicationContext context;

    /**
     * @param context 宿主上下文
     */
    public MqFeatureSubscriptionGuard(ApplicationContext context) {
        this.context = context;
    }

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        if (event.getApplicationContext() != context) {
            return;
        }
        if (!(context.getBeanProvider(ApplicationEventMulticaster.class).getIfAvailable()
                instanceof AbstractApplicationEventMulticaster multicaster)) {
            return;
        }
        multicaster.removeApplicationListeners(listener -> !keep(listener));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    private boolean keep(ApplicationListener<?> listener) {
        if (!(listener instanceof ApplicationListenerMethodAdapter adapter)) {
            return true;
        }
        Method method = adapter.getTargetMethod();
        String code = featureCode(method);
        if (code == null) {
            return true;
        }
        FeatureGate gate = current();
        if (gate == null) {
            return true;
        }
        return FeatureGateChecker.shouldRegister(gate, code, method.getDeclaringClass().getSimpleName());
    }

    private FeatureGate current() {
        CheckingFeatureGate checking = context.getBeanProvider(CheckingFeatureGate.class).getIfAvailable();
        if (checking != null) {
            return checking.effective();
        }
        return context.getBeanProvider(FeatureGate.class).getIfAvailable();
    }

    private static String featureCode(Method method) {
        RequiresFeature onMethod = method.getAnnotation(RequiresFeature.class);
        if (onMethod != null && !onMethod.value().isBlank()) {
            return onMethod.value();
        }
        RequiresFeature onType = method.getDeclaringClass().getAnnotation(RequiresFeature.class);
        if (onType != null && !onType.value().isBlank()) {
            return onType.value();
        }
        return null;
    }
}
