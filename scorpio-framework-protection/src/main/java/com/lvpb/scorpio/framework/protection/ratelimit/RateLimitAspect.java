package com.lvpb.scorpio.framework.protection.ratelimit;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.protection.annotation.RateLimit;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.protection.key.ProtectionKeyResolver;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.jspecify.annotations.Nullable;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Objects;

/**
 * 限流切面（全注解参数进桶 digest，改参即换桶）
 *
 * <p><b>桶键</b>：{@code scorpio:protection:ratelimit:{digest}}——digest 材料
 * = 方法签名 + 注解参数（permits/window）+ SpEL 维度值。<b>参数漂移免疫</b>：
 * 改参数 → digest 变 → 新桶新参数（老桶 expire 过期消亡）。</p>
 *
 * <p><b>切面序 -200</b>（过载保护先于幂等/锁/业务）。</p>
 *
 * <p><b>policy 接线</b>（消费端改造）：表值 QPS 优先于注解
 * ——经 {@link PolicyRateLimitSource}（policy 在场才注入，缺席 null 原语义）
 * 仅覆盖 permits/window 两参数；方法无 @RateLimit 不进切面=不无中生有；
 * 桶键 digest 不含表值：运维改额度不重置已有桶，老桶到期后消失。
 * burst 暂不消费。</p>
 *
 * <p><b>超限 429</b>（注解文案可配）；<b>Redis 故障 503</b>（fail-closed）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Aspect
public class RateLimitAspect implements Ordered {

    private final RateLimitService rateLimitService;
    private final ProtectionKeyResolver keyResolver;
    private final @Nullable PolicyRateLimitSource rateLimitPolicySource;

    /**
     * 构造注入。
     *
     * @param rateLimitService      限流门面
     * @param keyResolver           key 共享内核（SpEL 预置变量）
     * @param rateLimitPolicySource 策略限流取值器（可空——policy 缺席注解参数原语义）
     */
    public RateLimitAspect(RateLimitService rateLimitService, ProtectionKeyResolver keyResolver,
                           @Nullable PolicyRateLimitSource rateLimitPolicySource) {
        this.rateLimitService = rateLimitService;
        this.keyResolver = keyResolver;
        this.rateLimitPolicySource = rateLimitPolicySource;
    }

    /**
     * 限流拦截（方法级——先于幂等/锁/业务，超限 429）。
     *
     * @param pjp       切点
     * @param rateLimit 注解实例
     * @return 业务结果
     */
    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint pjp, RateLimit rateLimit) throws Throwable {
        Method method = ProtectionKeyResolver.resolveMethod(pjp);
        // SpEL 维度求值（空=全局方法级——维度值为 null 不参与 digest）
        String dimensionValue = (!StringUtils.hasText(rateLimit.key()))
                ? null
                : String.valueOf(keyResolver.evaluateSpel(rateLimit.key(), method, pjp.getArgs()));
        String bucketKey = bucketKey(method, rateLimit, dimensionValue);
        // 请求上的策略额度优先于注解，只改每秒许可数和窗口。
        Integer contextQps = Objects.isNull(rateLimitPolicySource)
                ? null : rateLimitPolicySource.currentQps();
        int permits = resolvePermits(rateLimit, contextQps);
        Duration window = resolveWindow(rateLimit, contextQps);
        if (!rateLimitService.tryAcquire(bucketKey, permits, window)) {
            throw new BusinessException(CoreExceptionCode.TOO_MANY_REQUESTS,
                    rateLimit.message(), null);
        }
        return pjp.proceed();
    }

    /**
     * 解析 permits（表值 QPS 优先——QPS 语义即每秒许可数；无表值注解参数原样）。
     *
     * @param rateLimit  注解
     * @param contextQps policy 表值 QPS（可空）
     * @return 生效许可数
     */
    int resolvePermits(RateLimit rateLimit, @Nullable Integer contextQps) {
        return Objects.nonNull(contextQps) ? contextQps : rateLimit.permits();
    }

    /**
     * 解析 window（表值优先时固定 1s——QPS 即每秒窗口；无表值注解窗口原样）。
     *
     * @param rateLimit  注解
     * @param contextQps policy 表值 QPS（可空）
     * @return 生效窗口
     */
    Duration resolveWindow(RateLimit rateLimit, @Nullable Integer contextQps) {
        if (Objects.nonNull(contextQps)) {
            return Duration.ofSeconds(1);
        }
        return org.springframework.boot.convert.DurationStyle.detectAndParse(rateLimit.window());
    }

    private String bucketKey(Method method, RateLimit rateLimit, @org.jspecify.annotations.Nullable String dimensionValue) {
        // digest 材料：方法签名+注解参数+维度值——参数进 digest（改参即换桶）
        String material = method.toGenericString() + "|"
                + rateLimit.permits() + "|" + rateLimit.window() + "|"
                + (Objects.isNull(dimensionValue) ? "" : dimensionValue);  // 三元表达式按格式化习惯保留——参数维度值语义清晰
        String digest = digest(material);
        return com.lvpb.scorpio.framework.protection.constant.ProtectionConstants.RATE_LIMIT_PREFIX
                + digest;
    }

    private String digest(String material) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(material.getBytes(StandardCharsets.UTF_8)))
                    .substring(0, com.lvpb.scorpio.framework.protection.constant.ProtectionConstants.DIGEST_HEX_LENGTH);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }

    /**
     * 切面顺序。
     *
     * @return 顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 200;
    }
}