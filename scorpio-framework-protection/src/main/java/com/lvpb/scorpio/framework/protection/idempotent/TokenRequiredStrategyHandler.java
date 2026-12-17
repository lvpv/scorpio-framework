package com.lvpb.scorpio.framework.protection.idempotent;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.protection.annotation.Idempotent;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.aspectj.lang.ProceedingJoinPoint;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * TOKEN_REQUIRED Token 前置策略
 *
 * <p><b>流程</b>：请求头 {@code X-Idempotent-Token} → {@link IdempotentTokenService}
 * 原子消费（Lua）→ 失败 TOKEN_INVALID 400 → 成功<b>委托</b> RETURN_CACHE 全流程
 * （装饰器组合）。</p>
 *
 * <p><b>不补偿契约</b>：消费成功后业务失败 Token 保持 CONSUMED——补偿=重放窗口；
 * 前端契约写死"失败重提=重新取 Token"。</p>
 *
 * <p><b>场景边界</b>：仅面向 HTTP 表单（RequestContextHolder 取头）；非 web
 * 上下文（后台调用）无 Token 语义——直接拒（fail-closed：Token 策略的调用
 * 姿态本身就是契约）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class TokenRequiredStrategyHandler implements IdempotentStrategyHandler {

    private final IdempotentTokenService tokenService;
    private final IdempotentStrategyHandler delegate;

    /**
     * 构造注入（委托 RETURN_CACHE 实例——装配期组装）。
     *
     * @param tokenService Token 门面（Lua 原子消费）
     * @param delegate      RETURN_CACHE 策略（消费成功后的完整回放流程）
     */
    public TokenRequiredStrategyHandler(IdempotentTokenService tokenService,
                                        IdempotentStrategyHandler delegate) {
        this.tokenService = tokenService;
        this.delegate = delegate;
    }

    /**
     * 先原子消费令牌，再交给内层策略。缺少令牌直接拒绝。
     *
     * @param joinPoint 切点
     * @param idempotentKey 幂等键
     * @param idempotent 注解
     * @return 业务结果
     */
    @Override
    public Object handle(ProceedingJoinPoint joinPoint, String idempotentKey,
                                 Idempotent idempotent) throws Throwable {
        String token = currentToken();
        if (!StringUtils.hasText(token)) {
            // 无 web 上下文/缺头——契约缺失直接拒（fail-closed：调用姿态即契约）
            throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
        }
        // 原子消费（失败=已消费/过期/伪造——400；不补偿契约见类注）
        tokenService.consume(token);
        return delegate.handle(joinPoint, idempotentKey, idempotent);
    }

    private @Nullable String currentToken() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest().getHeader(
                    com.lvpb.scorpio.framework.protection.constant.ProtectionConstants.IDEMPOTENT_TOKEN_HEADER);
        }
        return null;
    }
}