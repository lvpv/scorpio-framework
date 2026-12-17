package com.lvpb.scorpio.framework.job.config;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.job.registry.JobFeatureGate;
import com.lvpb.scorpio.framework.job.spi.JobContext;
import com.lvpb.scorpio.framework.job.spi.JobHandler;
import com.lvpb.scorpio.framework.job.spi.NonRetriableException;
import com.lvpb.scorpio.framework.plugin.feature.CheckingFeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGate;
import com.lvpb.scorpio.framework.plugin.feature.FeatureGateChecker;
import com.lvpb.scorpio.framework.plugin.feature.RequiresFeature;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.reflect.Method;
import java.util.Objects;

/**
 * plugin 在场时，按 {@link RequiresFeature} 决定任务能否注册和执行。
 *
 * @author lvpb
 * @since 2026-12-15
 */
final class PluginJobFeatureGate implements JobFeatureGate {

    private final ObjectProvider<CheckingFeatureGate> checking;
    private final ObjectProvider<FeatureGate> gates;

    PluginJobFeatureGate(ObjectProvider<CheckingFeatureGate> checking, ObjectProvider<FeatureGate> gates) {
        this.checking = checking;
        this.gates = gates;
    }

    /**
     * 该处理器当前是否允许登记。
     *
     * @param handler 处理器
     * @param code 编码
     * @return 是否满足
     */
    @Override
    public boolean allowRegister(JobHandler handler, String code) {
        FeatureGate gate = current();
        if (Objects.isNull(gate)) {
            return true;
        }
        return FeatureGateChecker.shouldRegister(gate, featureOf(handler), code);
    }

    /**
     * 执行前检查功能是否开放。
     *
     * @param handler 处理器
     * @param code 编码
     */
    @Override
    public void beforeExecute(JobHandler handler, String code) {
        FeatureGate gate = current();
        if (Objects.isNull(gate)) {
            return;
        }
        try {
            FeatureGateChecker.checkBeforeExecute(gate, featureOf(handler), code);
        } catch (FrameworkException ex) {
            throw new NonRetriableException(ex.getMessage(), ex);
        }
    }

    private FeatureGate current() {
        CheckingFeatureGate snapshot = checking.getIfAvailable();
        if (Objects.nonNull(snapshot)) {
            return snapshot.effective();
        }
        return gates.getIfAvailable();
    }

    private static String featureOf(JobHandler handler) {
        Class<?> type = handler.getClass();
        while (type.getName().contains("$$") && Objects.nonNull(type.getSuperclass())) {
            type = type.getSuperclass();
        }
        try {
            Method execute = type.getMethod("execute", JobContext.class);
            RequiresFeature onMethod = execute.getAnnotation(RequiresFeature.class);
            if (Objects.nonNull(onMethod)) {
                return onMethod.value();
            }
        } catch (NoSuchMethodException ignored) {
            // 继续看类注解
        }
        RequiresFeature onType = type.getAnnotation(RequiresFeature.class);
        return Objects.isNull(onType) ? null : onType.value();
    }
}
