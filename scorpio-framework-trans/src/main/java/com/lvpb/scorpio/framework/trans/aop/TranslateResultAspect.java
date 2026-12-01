package com.lvpb.scorpio.framework.trans.aop;

import com.lvpb.scorpio.framework.trans.annotation.TranslateResult;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.trans.annotation.TranslateResult;
import com.lvpb.scorpio.framework.trans.core.TranslationService;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;

import java.lang.reflect.Method;

/**
 * 方法级翻译切面（33 号 Q2——@TranslateResult 切返回值）。
 *
 * <p><b>三分派</b>由 {@link TranslationService#translate} 统一处理
 * （单对象/Iterable/PageResult 直接 instanceof——免疫 forge 反射猜
 * getRecords 的坑）。<b>fail-open</b>：切面全兜异常——翻译失败不炸
 * 主查询（Q7 一致哲学），warn 留定位凭据。</p>
 *
 * @author lvpb
 */
@Slf4j
@Aspect
public class TranslateResultAspect {

    private final TranslationService translationService;

    /**
     * 构造注入。
     *
     * @param translationService 翻译编排门面
     */
    public TranslateResultAspect(TranslationService translationService) {
        this.translationService = translationService;
    }

    /**
     * 环绕切面（切返回值——方法正常返回后翻译）。
     *
     * @param joinPoint 切点
     * @return 原返回值（翻译回填发生在原对象上）
     * @throws Throwable 方法本体的异常原样透传（翻译不吞业务异常）
     */
    @Around("@annotation(TranslateResult)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        Object result = joinPoint.proceed();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        TranslateResult annotation = method.getAnnotation(TranslateResult.class);
        if (ObjectUtil.isNull(annotation) || !annotation.enabled() || ObjectUtil.isNull(result)) {
            return result;
        }
        try {
            translationService.translate(result);
        } catch (Exception e) {
            // fail-open：翻译是展示增强——不炸主查询
            log.warn("[scorpio][trans] 方法返回值翻译失败（不影响主查询）: {}.{}",
                    method.getDeclaringClass().getSimpleName(), method.getName(), e);
        }
        return result;
    }
}
