package com.lvpb.scorpio.framework.trans.aop;

import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.trans.annotation.TranslateResult;
import com.lvpb.scorpio.framework.trans.core.TranslationService;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;

import java.lang.reflect.Method;
import java.util.Objects;

/**
 * {@link TranslateResult} 切面。脱敏失败等 {@link FrameworkException} 原样抛出，不把明文留下。
 *
 * @author lvpb
 * @since 2026-12-02
 */
@Slf4j
@Aspect
public class TranslateResultAspect {

    private final TranslationService translationService;

    /**
     * @param translationService 翻译门面
     */
    public TranslateResultAspect(TranslationService translationService) {
        this.translationService = translationService;
    }

    /**
     * @param joinPoint 切点
     * @return 原返回值（就地回填）
     * @throws Throwable 业务异常与脱敏失败原样抛出
     */
    @Around("@annotation(com.lvpb.scorpio.framework.trans.annotation.TranslateResult)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        Object result = joinPoint.proceed();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        TranslateResult annotation = method.getAnnotation(TranslateResult.class);
        if (Objects.isNull(annotation) || !annotation.enabled() || Objects.isNull(result)) {
            return result;
        }
        try {
            translationService.translate(result);
        } catch (FrameworkException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("[scorpio][trans] 方法返回值翻译失败（不影响主查询）: {}.{}",
                    method.getDeclaringClass().getSimpleName(), method.getName(), ex);
        }
        return result;
    }
}
