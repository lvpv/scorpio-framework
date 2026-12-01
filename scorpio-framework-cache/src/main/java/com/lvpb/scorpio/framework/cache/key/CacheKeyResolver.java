package com.lvpb.scorpio.framework.cache.key;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.cache.constant.CacheConstants;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.cache.identity.CacheIdentity;
import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;

/**
 * 四段混合 key 解析器（24 号 Q6 裁决）
 *
 * <p><b>物理 key 四段</b>：{@code scorpio:{app}:{cacheName}:{身份段}:{参数摘要16hex}}——
 * 骨架明文（运维 SCAN/按租户定位）+ 参数段 sha256 摘要（无密码共享实例敏感参数
 * 不落明文）。</p>
 *
 * <p><b>段位承载</b>：前两段由存储结构名（{@code scorpio:{app}:{cacheName}}——
 * RMapCache 结构名）承载；本解析器产出<b>逻辑 key</b>（{@code 身份段:摘要}——
 * map 条目键）；锁键由切面按 {@code 结构名:逻辑key:lock} 全段拼接（RLock 全局
 * 键空间需完整段隔离）。</p>
 *
 * <p><b>双材料源</b>：注解路径——显式 SpEL 之值 JSON / 默认<b>方法签名+全参</b>
 * JSON（修 forge 撞 key 坑）；门面路径——业务 key 字符串原文 JSON。</p>
 *
 * <p><b>身份缺失穿透</b>（Q4）：TENANT 缺租户 / TENANT_USER 缺用户 →
 * {@link Optional#empty()}（调用方穿透执行不缓存）。</p>
 *
 * @author lvpb
 */
public class CacheKeyResolver {

    private final ExpressionParser spelParser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNameDiscoverer = new DefaultParameterNameDiscoverer();

    /**
     * 构造（key 无 appCode 状态——前缀段由存储结构名承载，锁键全段由 lockKey 拼接）。
     */
    public CacheKeyResolver() {
    }

    /**
     * 解析逻辑 key（注解路径——材料：SpEL 值或方法签名+全参）。
     *
     * @param definition 缓存定义（scope 取身份档）
     * @param identity   当前身份材料
     * @param method     拦截方法（默认材料签名段）
     * @param args       方法实参
     * @param keySpel    显式 SpEL（空=默认材料）
     * @return 逻辑 key（身份段:摘要——map 条目键）；身份缺失返回 empty（穿透）
     */
    public Optional<String> resolve(CacheDefinition definition, CacheIdentity identity,
                                    Method method, Object[] args, @Nullable String keySpel) {
        String identitySegment = identitySegment(definition.scope(), identity);
        if (ObjectUtil.isNull(identitySegment)) {
            return Optional.empty();
        }
        String material = annotationMaterial(method, args, keySpel);
        return Optional.of(identitySegment + ":" + digest(material));
    }

    /**
     * 解析逻辑 key（门面路径——材料：业务 key 字符串原文）。
     *
     * @param definition 缓存定义
     * @param identity   当前身份材料
     * @param businessKey 业务 key（调用方原始串——digest 材料原文）
     * @return 逻辑 key；身份缺失返回 empty（穿透）
     */
    public Optional<String> resolveBusinessKey(CacheDefinition definition, CacheIdentity identity,
                                               String businessKey) {
        String identitySegment = identitySegment(definition.scope(), identity);
        if (ObjectUtil.isNull(identitySegment)) {
            return Optional.empty();
        }
        return Optional.of(identitySegment + ":" + digest(JsonUtils.toJson(businessKey)));
    }

    /**
     * 锁键全段拼接（击穿互斥——RLock 全局键空间需完整段隔离）。
     *
     * @param structurePrefix 结构名前缀（scorpio:{app}:{cacheName}）
     * @param logicalKey      逻辑 key（身份段:摘要）
     * @return 锁键（结构名:逻辑key:lock）
     */
    public String lockKey(String structurePrefix, String logicalKey) {
        return structurePrefix + ":" + logicalKey + CacheConstants.LOCK_KEY_SUFFIX;
    }

    private @Nullable String identitySegment(CacheScope scope, CacheIdentity identity) {
        return switch (scope) {
            case GLOBAL -> CacheConstants.IDENTITY_GLOBAL;
            case TENANT -> ObjectUtil.isNull(identity.tenantId())
                    ? null
                    : CacheConstants.IDENTITY_TENANT_PREFIX + identity.tenantId();
            case TENANT_USER -> ObjectUtil.isNull(identity.tenantId()) || ObjectUtil.isNull(identity.userId())
                    ? null
                    : CacheConstants.IDENTITY_TENANT_PREFIX + identity.tenantId()
                    + CacheConstants.IDENTITY_USER_PREFIX + identity.userId();
            case TENANT_USER_ORG -> ObjectUtil.isNull(identity.tenantId())
                    || ObjectUtil.isNull(identity.userId()) || ObjectUtil.isNull(identity.orgId())
                    ? null
                    : CacheConstants.IDENTITY_TENANT_PREFIX + identity.tenantId()
                    + CacheConstants.IDENTITY_USER_PREFIX + identity.userId()
                    + CacheConstants.IDENTITY_ORG_PREFIX + identity.orgId();
            // 哨兵档——注册校验已拒绝，防御性穿透（安全方向）
            case UNDEFINED -> null;
        };
    }

    private String annotationMaterial(Method method, Object[] args, @Nullable String keySpel) {
        if (StrUtil.isBlank(keySpel)) {
            // 默认材料：方法签名 + 全参（修 forge 撞 key 坑——同 cacheName 多方法免疫）
            // Arrays.asList 而非 List.of——null 实参合法（List.of 遇 null NPE，批 8 评审修复）
            Object[] safeArgs = ObjectUtil.isNull(args) ? new Object[0] : args;
            return method.toGenericString() + "|" + JsonUtils.toJson(java.util.Arrays.asList(safeArgs));
        }
        StandardEvaluationContext context = new MethodBasedEvaluationContext(
                null, method, args, parameterNameDiscoverer);
        Expression expression = spelParser.parseExpression(keySpel);
        return JsonUtils.toJson(expression.getValue(context));
    }

    private String digest(String material) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(material.getBytes(StandardCharsets.UTF_8));
            // 16 hex=64bit——单缓存 10^7 量级 key 空间碰撞可忽略（24 号 Q6）
            return HexFormat.of().formatHex(hash).substring(0, CacheConstants.DIGEST_HEX_LENGTH);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 JDK 内建必在——理论不可达
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }
}
