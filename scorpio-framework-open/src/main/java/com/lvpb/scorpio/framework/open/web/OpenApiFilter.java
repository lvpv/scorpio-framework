package com.lvpb.scorpio.framework.open.web;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.context.ActorType;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import com.lvpb.scorpio.framework.open.audit.OpenAuditPublisher;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import com.lvpb.scorpio.framework.open.policy.OpenPolicyResolver;
import com.lvpb.scorpio.framework.open.policy.OpenResolved;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.protection.ratelimit.RateLimitService;
import com.lvpb.scorpio.framework.protection.sign.SignAppCredentials;
import com.lvpb.scorpio.framework.protection.sign.SignAppProvider;
import com.lvpb.scorpio.framework.protection.sign.SignVerificationMaterial;
import com.lvpb.scorpio.framework.protection.sign.SignatureService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;

/**
 * 开放接口编排过滤器（28 号 Q2~Q7——防线组合链，序 HIGHEST+45）
 *
 * <p><b>编排序</b>（每环节失败即拒绝+审计，绝不降级放行）：</p>
 * <ol>
 *   <li>开放判定（注解/路径命中——非开放请求零开销直通）</li>
 *   <li>行为合成（Q3：动态&gt;注解&gt;路径——熔断覆盖即拒）</li>
 *   <li>验签+防重放（Q2 复用 protection SignatureService——body 预读回放真实入签）</li>
 *   <li>调用方配额（Q5 复用 RateLimitService——null 不限/0 熔断/超限 429+Retry-After）</li>
 *   <li>身份与租户（Q7：凭据即身份——serviceUserId 进 ExecutionIdentity[SERVICE]、
 *       tenantId 进 TenantContext，均覆盖先行值[防线身份权威]）</li>
 *   <li>chain → 业务</li>
 *   <li>finally：审计发布（Q6 拒绝也记）+ 上下文清理（自设自清）</li>
 * </ol>
 *
 * <p><b>P2-⑨ auth 缺席降级</b>：验签通过本身即身份证明——凭据档案的
 * serviceUserId/tenantId 照常注入（auth 只是身份消费方之一，注入逻辑归 core
 * 上下文不依赖 auth）。</p>
 *
 * @author lvpb
 */
public class OpenApiFilter extends OncePerRequestFilter {

    private final OpenApiRegistry registry;
    private final OpenPolicyResolver policyResolver;
    private final SignatureService signatureService;
    private final SignAppProvider signAppProvider;
    private final RateLimitService rateLimitService;
    private final OpenAuditPublisher auditPublisher;

    /**
     * 构造注入。
     *
     * @param registry         声明登记表
     * @param policyResolver    行为裁决合成器
     * @param signatureService  验签内核（protection 复用）
     * @param signAppProvider   凭据 SPI（protection 复用）
     * @param rateLimitService  限流内核（protection 复用）
     * @param auditPublisher    审计发布器（mq 事件+slf4j 双轨）
     */
    public OpenApiFilter(OpenApiRegistry registry, OpenPolicyResolver policyResolver,
                        SignatureService signatureService, SignAppProvider signAppProvider,
                        RateLimitService rateLimitService, OpenAuditPublisher auditPublisher) {
        this.registry = registry;
        this.policyResolver = policyResolver;
        this.signatureService = signatureService;
        this.signAppProvider = signAppProvider;
        this.rateLimitService = rateLimitService;
        this.auditPublisher = auditPublisher;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String uri = normalizeUri(request);
        if (!registry.isOpen(uri)) {
            filterChain.doFilter(request, response);
            return;
        }
        OpenApi annotation = registry.annotationOf(uri);
        OpenResolved resolved = policyResolver.resolve(annotation, uri, request.getMethod());
        if (!resolved.enabled()) {
            // 动态熔断（Q3 运营一键下线——无需重启）
            response.sendError(404);
            return;
        }
        // body 预读回放（验签真实入签——实现期修正：ContentCachingRequestWrapper 消费时缓存
        // 在 chain 前拿不到 body）
        OpenApiBodyCachingRequest wrapped = new OpenApiBodyCachingRequest(request);
        try {
            dispatch(wrapped, response, filterChain, uri, resolved);
        } finally {
            auditPublisher.closeRequest();
        }
    }

    private void dispatch(OpenApiBodyCachingRequest request, HttpServletResponse response,
                          FilterChain filterChain, String uri, OpenResolved resolved)
            throws ServletException, IOException {
        String appId = StrUtil.trimToNull(request.getHeader(ProtectionConstants.HEADER_APP_ID));
        try {
            assertBodyWithinLimit(request);
            SignAppCredentials credentials = verifyAndLoad(request, uri, resolved, appId);
            enforceRateLimit(request, response, resolved, credentials, appId);
            establishIdentity(credentials);
            request.setAttribute(OpenConstants.APP_ID_ATTRIBUTE, appId);
            request.setAttribute(OpenConstants.RESOLVED_ATTRIBUTE, resolved);
            auditPublisher.openContext(appId, resolved, uri, request.getMethod(),
                    request.getRemoteAddr());
            filterChain.doFilter(request, response);
            auditPublisher.recordSuccess();
        } catch (Exception e) {
            auditPublisher.recordRejection(e);
            throw e;
        }
    }

    /**
     * 验签+防重放（Q2 复用——材料化组装：头协议 protection 既有四头）。
     *
     * @return 验签通过且加载的凭据（凭据即身份——Q7）
     */
    private SignAppCredentials verifyAndLoad(OpenApiBodyCachingRequest request, String uri,
                                             OpenResolved resolved, @Nullable String appId) {
        if (!resolved.sign()) {
            // 显式降签（@OpenApi(sign=false)）——凭据可缺席（公开查询类接口）
            return StrUtil.isNotBlank(appId) ? signAppProvider.findByAppId(appId) : null;
        }
        if (StrUtil.isBlank(appId)) {
            throw new BusinessException(CoreExceptionCode.CLIENT_UNAUTHORIZED);
        }
        String timestamp = request.getHeader(ProtectionConstants.HEADER_TIMESTAMP);
        String nonce = request.getHeader(ProtectionConstants.HEADER_NONCE);
        String signature = request.getHeader(ProtectionConstants.HEADER_SIGNATURE);
        if (StrUtil.isBlank(timestamp) || StrUtil.isBlank(nonce) || StrUtil.isBlank(signature)) {
            throw new BusinessException(CoreExceptionCode.CLIENT_UNAUTHORIZED);
        }
        SignVerificationMaterial material = new SignVerificationMaterial(
                appId, Long.parseLong(timestamp), nonce,
                request.getMethod(), uri,
                sha256Hex(request.cachedBody()), signature);
        signatureService.verify(material);
        return signAppProvider.findByAppId(appId);
    }

    /**
     * 调用方配额（Q5——null 不限；0 熔断；超限 429+Retry-After）。
     */
    private void enforceRateLimit(OpenApiBodyCachingRequest request, HttpServletResponse response,
                                  OpenResolved resolved, @Nullable SignAppCredentials credentials, String appId) {
        if (!resolved.rateLimit() || ObjectUtil.isNull(credentials)) {
            return;
        }
        // Q3/Q5 裁决兑现（完整评审 P1 修正）：动态策略 qps 覆盖优先于凭据档案
        Integer qps = ObjectUtil.isNotNull(resolved.qps()) ? resolved.qps() : credentials.rateLimitQps();
        if (ObjectUtil.isNull(qps)) {
            return;
        }
        if (qps == 0) {
            // 显式熔断该调用方（Q5 0/null 分野）
            throw new BusinessException(CoreExceptionCode.TOO_MANY_REQUESTS);
        }
        if (!rateLimitService.tryAcquire(
                OpenConstants.RATE_LIMIT_KEY_PREFIX + appId, qps, Duration.ofSeconds(1))) {
            // Q5 承诺兑现（完整评审 P2）：429 补 Retry-After——调用方可编程退避
            response.setHeader("Retry-After", "1");
            throw new BusinessException(CoreExceptionCode.TOO_MANY_REQUESTS);
        }
    }

    /**
     * body 超限清晰错（完整评审 P2）：预读超限不进验签（空体摘要必然
     * SIGN_INVALID 的模糊错）——显式 OPEN_BODY_TOO_LARGE 拒绝+审计。
     */
    private void assertBodyWithinLimit(OpenApiBodyCachingRequest request) {
        if (request.isOverflowed()) {
            throw new BusinessException(CoreExceptionCode.REQUEST_BODY_TOO_LARGE);
        }
    }

    /**
     * 身份与租户建立（Q7——凭据即身份；防线身份覆盖先行 token 身份[P2-⑩]）。
     */
    private void establishIdentity(@Nullable SignAppCredentials credentials) {
        if (ObjectUtil.isNull(credentials)) {
            return;
        }
        if (ObjectUtil.isNotNull(credentials.tenantId())) {
            TenantContext.setTenantId(credentials.tenantId());
        }
        if (ObjectUtil.isNotNull(credentials.serviceUserId())) {
            ExecutionIdentityContext.set(ExecutionIdentity.builder()
                    .actorType(ActorType.SERVICE)
                    .serviceUserId(credentials.serviceUserId())
                    .build());
        }
    }

    /**
     * contextPath 剥离归一化（26 号 Q7 姿势——registry 模式与策略路径均不含 contextPath）。
     */
    private String normalizeUri(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (StrUtil.isNotBlank(contextPath) && requestUri.startsWith(contextPath)) {
            String stripped = requestUri.substring(contextPath.length());
            return StrUtil.isEmpty(stripped) ? "/" : stripped;
        }
        return requestUri;
    }

    private String sha256Hex(byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(ObjectUtil.isNull(body) ? new byte[0] : body));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 摘要算法不可用", e);
        }
    }

}
