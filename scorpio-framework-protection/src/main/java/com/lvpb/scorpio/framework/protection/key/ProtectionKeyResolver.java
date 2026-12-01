package com.lvpb.scorpio.framework.protection.key;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.RequestContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.UserContext;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import org.jspecify.annotations.Nullable;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * 防护域共享 key 解析器（25 号 Q2 共享内核——四注解共用）
 *
 * <p><b>职责</b>：材料（SpEL 或方法签名+参数规范化 JSON）→ sha256 摘要 16 hex；
 * 幂等域另加身份段（{@link ProtectionScope}）。锁/限流不自动加身份段（业务
 * 维度归 SpEL——Q6/Q7 裁决）。</p>
 *
 * <p><b>SpEL 预置变量三件套</b>（限流 key 消费、锁可选消费）：{@code #ip}
 * （RequestContext）/ {@code #userId}（UserContext）/ {@code #tenantId}
 * （TenantContext）。</p>
 *
 * <p><b>规范化纪律</b>（forge SpelUtil 坑免疫）：SpEL 求值异常 = <b>上抛</b>
 * （fail-fast——静默归一空前缀会让全部请求共享单键串台）；参数序列化经
 * {@link #PROTECTION_MAPPER}（双排序特性：Map 按键序 + Bean 字段字典序——
 * 序列化即规范化，防 HashMap 迭代序抖动——比 forge 手写 canonicalize 递归
 * 更简且 Jackson 官方特性）。</p>
 *
 * <p><b>身份缺失穿透</b>（幂等 scope 档）：缺租户/用户 → {@link Optional#empty()}
 * ——不防护不降级共享（fail-safe：降级共享=跨租户串台拦截）。</p>
 *
 * @author lvpb
 */
public class ProtectionKeyResolver {

    /**
     * 规范化序列化 mapper（双排序特性——材料序列化天然稳定：
     * SORT_PROPERTIES_ALPHABETICALLY（Bean 字段字典序）+
     * ORDER_MAP_ENTRIES_BY_KEYS（Map 键序）——防 HashMap 迭代序抖动的
     * forge SpelUtil 坑免疫，Jackson 3 官方特性优于手写 canonicalize 递归；
     * 独立 JsonMapper 不复用 cache 的 Bean——ObjectProvider 按类型取的
     * NoUnique 风险，评审 P2 决议）
     */
    private static final tools.jackson.databind.ObjectMapper PROTECTION_MAPPER =
            tools.jackson.databind.json.JsonMapper.builder()
                    .enable(tools.jackson.databind.MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
                    .enable(tools.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                    .build();

    private final ExpressionParser spelParser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    /**
     * 解析防护键（无身份段——锁/限流域）。
     *
     * @param method 目标方法（默认材料签名段）
     * @param args   方法实参
     * @param keySpel 显式 SpEL（空=默认材料）
     * @return 防护键（摘要 16 hex）
     */
    public String resolve(Method method, Object[] args, @Nullable String keySpel) {
        return digest(material(method, args, keySpel));
    }

    /**
     * 解析幂等键（带身份段——scope 档）。
     *
     * @param scope   幂等隔离档
     * @param method  目标方法
     * @param args    实参
     * @param keySpel 显式 SpEL
     * @return 幂等键（身份段:摘要）；身份缺失返回 empty（穿透——不防护）
     */
    public Optional<String> resolveIdempotent(ProtectionScope scope, Method method,
                                              Object[] args, @Nullable String keySpel) {
        String identitySegment = identitySegment(scope);
        if (ObjectUtil.isNull(identitySegment)) {
            // 身份缺失穿透（fail-safe：降级共享=跨租户串台拦截，穿透仅此请求失防护）
            return Optional.empty();
        }
        return Optional.of(identitySegment + ":" + digest(material(method, args, keySpel)));
    }

    /**
     * SpEL 求值（预置三变量 + 参数名绑定——异常上抛 fail-fast，不静默）。
     *
     * @param keySpel SpEL 表达式
     * @param method  目标方法
     * @param args    实参
     * @return 求值结果（可为 null——SpEL 表达式自身语义）
     */
    public Object evaluateSpel(String keySpel, Method method, Object[] args) {
        Object[] safeArgs = ObjectUtil.isNull(args) ? new Object[0] : args;
        MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                null, method, safeArgs, parameterNameDiscoverer);
        // 预置变量三件套（限流 #ip/#userId/#tenantId 的数据源——锁同款可选）
        context.setVariable("ip", RequestContext.getClientIp());
        context.setVariable("userId", UserContext.getUserId());
        context.setVariable("tenantId", TenantContext.getTenantId());
        Expression expression = spelParser.parseExpression(keySpel);
        return expression.getValue(context);
    }

    private @Nullable String identitySegment(ProtectionScope scope) {
        return switch (scope) {
            case GLOBAL -> "global";
            case TENANT -> ObjectUtil.isNull(TenantContext.getTenantId())
                    ? null
                    : "t:" + TenantContext.getTenantId();
            case TENANT_USER -> ObjectUtil.isNull(TenantContext.getTenantId())
                    || ObjectUtil.isNull(UserContext.getUserId())
                    ? null
                    : "t:" + TenantContext.getTenantId() + ":u:" + UserContext.getUserId();
        };
    }

    private String material(Method method, Object[] args, @Nullable String keySpel) {
        if (StrUtil.isBlank(keySpel)) {
            // 默认材料：方法签名 + 参数规范化 JSON（PROTECTION_MAPPER 双排序——序列化即规范化）
            Object[] safeArgs = ObjectUtil.isNull(args) ? new Object[0] : args;
            return method.toGenericString() + "|" + PROTECTION_MAPPER.writeValueAsString(
                    java.util.Arrays.asList(safeArgs));
        }
        Object spelValue = evaluateSpel(keySpel, method, args);
        return PROTECTION_MAPPER.writeValueAsString(spelValue);
    }

    /**
     * 切点方法解析（三切面共享——@Idempotent/@RateLimit/@Lock 同款姿势）。
     *
     * @param joinPoint 切点
     * @return 最具体方法（AopUtils 解析到实现类）
     */
    public static java.lang.reflect.Method resolveMethod(
            org.aspectj.lang.ProceedingJoinPoint joinPoint) {
        java.lang.reflect.Method declared =
                ((org.aspectj.lang.reflect.MethodSignature) joinPoint.getSignature()).getMethod();
        Class<?> target = ObjectUtil.isNotNull(joinPoint.getTarget())
                ? joinPoint.getTarget().getClass()
                : declared.getDeclaringClass();
        return org.springframework.aop.support.AopUtils.getMostSpecificMethod(declared, target);
    }

    private String digest(String material) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash)
                    .substring(0, ProtectionConstants.DIGEST_HEX_LENGTH);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }
}
