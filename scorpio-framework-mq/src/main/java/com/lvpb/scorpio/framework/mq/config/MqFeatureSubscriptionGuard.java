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
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.Objects;

/**
 * 启动完成后摘掉功能未开放的 {@code @EventListener}。没有门禁 Bean 时不改订阅。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public class MqFeatureSubscriptionGuard implements ApplicationListener<ContextRefreshedEvent>, Ordered {

    private final ApplicationContext context;

    /**
     * @param context 宿主上下文
     */
    public MqFeatureSubscriptionGuard(ApplicationContext context) {
        this.context = context;
    }

    /**
     * 上下文刷新后，摘掉功能未开放的事件监听。
     *
     * @param event 事件
     */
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

    /**
     * 返回执行顺序，数值越小越先执行。
     *
     * @return 数值
     */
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
        if (Objects.isNull(code)) {
            return true;
        }
        FeatureGate gate = current();
        if (Objects.isNull(gate)) {
            return true;
        }
        return FeatureGateChecker.shouldRegister(gate, code, method.getDeclaringClass().getSimpleName());
    }

    private FeatureGate current() {
        CheckingFeatureGate checking = context.getBeanProvider(CheckingFeatureGate.class).getIfAvailable();
        if (Objects.nonNull(checking)) {
            return checking.effective();
        }
        return context.getBeanProvider(FeatureGate.class).getIfAvailable();
    }

    private static String featureCode(Method method) {
        RequiresFeature onMethod = method.getAnnotation(RequiresFeature.class);
        if (Objects.nonNull(onMethod) && StringUtils.hasText(onMethod.value())) {
            return onMethod.value();
        }
        RequiresFeature onType = method.getDeclaringClass().getAnnotation(RequiresFeature.class);
        if (Objects.nonNull(onType) && StringUtils.hasText(onType.value())) {
            return onType.value();
        }
        return null;
    }
}
