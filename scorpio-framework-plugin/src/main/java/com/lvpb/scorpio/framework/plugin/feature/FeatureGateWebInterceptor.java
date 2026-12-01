package com.lvpb.scorpio.framework.plugin.feature;

import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * FeatureGate Web 拦截器（38 号 Q3 四点门禁之①——HTTP 入口）。
 *
 * <p><b>形态</b>：吸收 forge FeatureGateInterceptor（HandlerInterceptor）
 * ——拦 Controller/HandlerMethod 上的 {@link RequiresFeature}。
 * 未标注的 Handler 零感知直通。</p>
 *
 * @author lvpb
 */
public class FeatureGateWebInterceptor implements HandlerInterceptor {

    private final FeatureGate featureGate;

    /**
     * 构造注入。
     *
     * @param featureGate 功能门禁
     */
    public FeatureGateWebInterceptor(FeatureGate featureGate) {
        this.featureGate = featureGate;
    }

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        // 方法注解优先于类注解（方法级细粒度）
        RequiresFeature requires = handlerMethod.getMethodAnnotation(RequiresFeature.class);
        if (ObjectUtil.isNull(requires)) {
            requires = handlerMethod.getBeanType().getAnnotation(RequiresFeature.class);
        }
        if (ObjectUtil.isNull(requires)) {
            return true;
        }
        if (!featureGate.isEnabled(requires.value())) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN, "功能未开放: " + requires.value(), null);
        }
        return true;
    }
}
