package com.lvpb.scorpio.framework.plugin.feature;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;

/**
 * Service 门禁。方法注解优先；类注解不重复包住已标注的方法。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Aspect
public class FeatureGateAspect {

    private final FeatureGate featureGate;

    /**
     * @param featureGate 有效门禁
     */
    public FeatureGateAspect(FeatureGate featureGate) {
        this.featureGate = featureGate;
    }

    /**
     * @param joinPoint       切点
     * @param requiresFeature 方法注解
     * @return 方法结果
     * @throws Throwable 目标异常
     */
    @Around("@annotation(requiresFeature)")
    public Object aroundMethod(ProceedingJoinPoint joinPoint, RequiresFeature requiresFeature) throws Throwable {
        return proceedIfEnabled(joinPoint, requiresFeature.value());
    }

    /**
     * @param joinPoint       切点
     * @param requiresFeature 类注解
     * @return 方法结果
     * @throws Throwable 目标异常
     */
    @Around("@within(requiresFeature) && !@annotation(com.lvpb.scorpio.framework.plugin.feature.RequiresFeature)")
    public Object aroundClass(ProceedingJoinPoint joinPoint, RequiresFeature requiresFeature) throws Throwable {
        if (joinPoint.getSignature() instanceof MethodSignature signature
                && signature.getMethod().isAnnotationPresent(RequiresFeature.class)) {
            return joinPoint.proceed();
        }
        return proceedIfEnabled(joinPoint, requiresFeature.value());
    }

    private Object proceedIfEnabled(ProceedingJoinPoint joinPoint, String featureCode) throws Throwable {
        if (!featureGate.isEnabled(featureCode)) {
            throw new FrameworkException(PluginReason.PLUGIN_FEATURE_DISABLED, "功能未开放: " + featureCode);
        }
        return joinPoint.proceed();
    }
}
