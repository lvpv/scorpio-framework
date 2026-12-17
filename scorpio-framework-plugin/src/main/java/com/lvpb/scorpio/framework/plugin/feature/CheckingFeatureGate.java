package com.lvpb.scorpio.framework.plugin.feature;

import com.lvpb.scorpio.framework.plugin.config.ScorpioPluginProperties.CheckMode;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 检查模式。STRICT 每次询问当前门禁；STARTUP 在单例就绪后把已声明功能码冻成快照。
 *
 * @author lvpb
 * @since 2026-12-15
 */
public final class CheckingFeatureGate implements SmartInitializingSingleton {

    private final FeatureGate delegate;
    private final CheckMode mode;
    private final @Nullable ApplicationContext applicationContext;
    private volatile Map<String, Boolean> snapshot;

    /**
     * @param delegate           原始门禁
     * @param mode               检查模式
     * @param applicationContext 用于收集 {@link RequiresFeature}；纯函数快照可空
     */
    public CheckingFeatureGate(FeatureGate delegate, CheckMode mode,
                               @Nullable ApplicationContext applicationContext) {
        this.delegate = delegate;
        this.mode = mode;
        this.applicationContext = applicationContext;
    }

    /**
     * 已冻结的 STARTUP 快照，供测试和调用方在上下文之外构造。
     *
     * @param delegate 原始门禁
     * @param codes    启动时声明的功能码
     * @return 只读快照
     */
    public static CheckingFeatureGate freeze(FeatureGate delegate, Set<String> codes) {
        CheckingFeatureGate gate = new CheckingFeatureGate(delegate, CheckMode.STARTUP, null);
        gate.snapshot = capture(delegate, codes);
        return gate;
    }

    /**
     * @return 拦截器、切面和 job/mq 应使用的门禁
     */
    public FeatureGate effective() {
        return new FeatureGate() {
            /**
             * 是否已启用。
             *
             * {@inheritDoc}
             *
             * @param featureCode 功能编码
             * @return 是否成立
             */
            @Override
            public boolean isEnabled(String featureCode) {
                return CheckingFeatureGate.this.isEnabled(featureCode);
            }

            /**
             * 返回版本或形态。
             *
             * {@inheritDoc}
             *
             * @return 文本
             */
            @Override
            public String edition() {
                return delegate.edition();
            }
        };
    }

    /**
     * @param featureCode 功能码
     * @return 是否开放
     */
    public boolean isEnabled(String featureCode) {
        Map<String, Boolean> frozen = snapshot;
        if (mode == CheckMode.STARTUP && Objects.nonNull(frozen)) {
            return Boolean.TRUE.equals(frozen.get(featureCode));
        }
        return delegate.isEnabled(featureCode);
    }

    /**
     * 全部单例就绪后做启动检查或注册。
     *
     * {@inheritDoc}
     */
    @Override
    public void afterSingletonsInstantiated() {
        if (mode != CheckMode.STARTUP || Objects.isNull(applicationContext) || Objects.nonNull(snapshot)) {
            return;
        }
        snapshot = capture(delegate, RequiresFeatureCodes.collect(applicationContext));
    }

    private static Map<String, Boolean> capture(FeatureGate delegate, Set<String> codes) {
        Map<String, Boolean> map = new LinkedHashMap<>();
        for (String code : codes) {
            map.put(code, delegate.isEnabled(code));
        }
        return Map.copyOf(map);
    }
}
