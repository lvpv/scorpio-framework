package com.lvpb.scorpio.framework.open.idempotency;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 开放幂等切面（28 号 Q4——@OpenApi(idempotent=true) 方法 Around 包裹）
 *
 * <p><b>编排分层</b>：防线在 Filter 层（签名/限流/身份先完成），幂等在 AOP 层
 * （需方法返回值做快照）。appId 从 Filter 建立的请求属性取（P2 序确认：45 先于
 * MVC/AOP）。</p>
 *
 * <p><b>非 HTTP 调用</b>（无 Filter 建立属性）：拒绝幂等执行（幂等键必在验签
 * 后的开放语义内——错误码为幂等键缺失类非凭据 401）。</p>
 *
 * @author lvpb
 */
@Aspect
public class OpenIdempotencyAspect {

    /**
     * 幂等头缺失拒绝：@OpenApi(idempotent=true) 的接口调用方必带——先于幂等服务
     * 校验（可观测的 401 优于设施内部的 400）。
     */
    static final String IDEMPOTENCY_HEADER =
            com.lvpb.scorpio.framework.open.constant.OpenConstants.IDEMPOTENCY_KEY_HEADER;

    private final IdempotencyService idempotencyService;

    /**
     * 构造注入。
     *
     * @param idempotencyService 幂等门面
     */
    public OpenIdempotencyAspect(IdempotencyService idempotencyService) {
        this.idempotencyService = idempotencyService;
    }

    /**
     * 被@OpenApi(idempotent=true) 方法包裹。
     *
     * @param joinPoint 切点
     * @return 业务返回或快照回放
     * @throws Throwable 业务异常透传
     */
    @Around("@annotation(openApi)")
    public Object around(@NonNull ProceedingJoinPoint joinPoint, OpenApi openApi) throws Throwable {
        if (!openApi.idempotent()) {
            return joinPoint.proceed();
        }
        HttpServletRequest request = currentRequest();
        if (ObjectUtil.isNull(request)) {
            throw new IllegalStateException("开放幂等仅在 HTTP 请求上下文可用");
        }
        String rawKey = request.getHeader(IDEMPOTENCY_HEADER);
        if (StrUtil.isBlank(rawKey)) {
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        String appId = (String) request.getAttribute(
                com.lvpb.scorpio.framework.open.constant.OpenConstants.APP_ID_ATTRIBUTE);
        return idempotencyService.execute(appId, rawKey, () -> {
            try {
                return joinPoint.proceed();
            } catch (RuntimeException e) {
                throw e;
            } catch (Throwable e) {
                throw new IllegalStateException(e);
            }
        });
    }

    private @Nullable HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

}
