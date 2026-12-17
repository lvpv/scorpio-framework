package com.lvpb.scorpio.framework.plugin.feature;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.plugin.exception.PluginReason;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * HTTP 门禁。未标注 {@link RequiresFeature} 的处理器直接通过。
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class FeatureGateWebInterceptor implements HandlerInterceptor {

    private final FeatureGate featureGate;

    /**
     * @param featureGate 有效门禁
     */
    public FeatureGateWebInterceptor(FeatureGate featureGate) {
        this.featureGate = featureGate;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param request 请求
     * @param response 响应
     * @param handler 处理器
     * @return 是否成立
     */
    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                             @NonNull Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        RequiresFeature requires = handlerMethod.getMethodAnnotation(RequiresFeature.class);
        if (Objects.isNull(requires)) {
            requires = handlerMethod.getBeanType().getAnnotation(RequiresFeature.class);
        }
        if (Objects.isNull(requires)) {
            return true;
        }
        if (!featureGate.isEnabled(requires.value())) {
            throw new FrameworkException(PluginReason.PLUGIN_FEATURE_DISABLED, "功能未开放: " + requires.value());
        }
        return true;
    }
}
