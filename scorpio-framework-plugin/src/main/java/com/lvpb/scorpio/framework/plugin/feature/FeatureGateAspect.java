package com.lvpb.scorpio.framework.plugin.feature;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

/**
 * FeatureGate AOP 切面（38 号 Q3 四点门禁之②——Service 内部调用）。
 *
 * <p><b>切点</b>：{@code @annotation} 匹配——<b>未标注方法零织入零开销</b>
 * （匹配发生在启动期织入阶段，运行期无判断）。标注方法的每次调用做一次
 * {@code isEnabled} 检查（许可运行期可变感知——STRICT 模式）。</p>
 *
 * <p><b>根治 forge 问题 7 绕过面①</b>：内部代码 @Autowired 注入 Service
 * 直调方法不经过 MVC 链——本切面是 Service 层唯一干净挂点（方法级：
 * 同一 Service 可有的方法需门禁有的不需要）。</p>
 *
 * @author lvpb
 */
@Aspect
public class FeatureGateAspect {

    private final FeatureGate featureGate;

    /**
     * 构造注入。
     *
     * @param featureGate 功能门禁
     */
    public FeatureGateAspect(FeatureGate featureGate) {
        this.featureGate = featureGate;
    }

    /**
     * 门禁切面（@RequiresFeature 标注的方法——方法注解优先，类注解次之）。
     *
     * @param joinPoint 切点
     * @param requiresFeature 注解（方法上的——切点绑定）
     * @return 目标方法返回值
     * @throws Throwable 目标方法异常透传
     */
    @Around("@annotation(requiresFeature)")
    public Object around(ProceedingJoinPoint joinPoint, RequiresFeature requiresFeature) throws Throwable {
        return proceedIfEnabled(joinPoint, requiresFeature.value());
    }

    /**
     * 类级注解切面（@RequiresFeature 标注的类的全部公开方法）。
     *
     * @param joinPoint 切点
     * @return 目标方法返回值
     * @throws Throwable 透传
     */
    @Around("@within(requiresFeature)")
    public Object aroundClass(ProceedingJoinPoint joinPoint, RequiresFeature requiresFeature) throws Throwable {
        return proceedIfEnabled(joinPoint, requiresFeature.value());
    }

    private Object proceedIfEnabled(ProceedingJoinPoint joinPoint, String featureCode) throws Throwable {
        if (!featureGate.isEnabled(featureCode)) {
            throw new BusinessException(CoreExceptionCode.FORBIDDEN, "功能未开放: " + featureCode, null);
        }
        return joinPoint.proceed();
    }
}
