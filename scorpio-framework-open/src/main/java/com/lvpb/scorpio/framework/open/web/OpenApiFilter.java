package com.lvpb.scorpio.framework.open.web;

import com.lvpb.scorpio.framework.core.context.ActorType;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.open.audit.OpenAuditPublisher;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import com.lvpb.scorpio.framework.open.exception.OpenReason;
import com.lvpb.scorpio.framework.open.idempotency.IdempotencyOutcome;
import com.lvpb.scorpio.framework.open.idempotency.IdempotencyService;
import com.lvpb.scorpio.framework.open.idempotency.IdempotencySnapshot;
import com.lvpb.scorpio.framework.open.policy.OpenPolicyResolver;
import com.lvpb.scorpio.framework.open.policy.OpenResolved;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.protection.ratelimit.RateLimitService;
import com.lvpb.scorpio.framework.protection.sign.SignAppCredentials;
import com.lvpb.scorpio.framework.protection.sign.SignVerificationMaterial;
import com.lvpb.scorpio.framework.protection.sign.SignatureService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Objects;

/**
 * 开放接口编排过滤器（身份 Filter 之后；自设自清）。
 *
 * <p>非开放请求直接放行。判定开放后立刻开审计槽（头里的 appId 即可，验签失败也记）。
 * {@code sign=false} 匿名，不查凭据、不写身份。{@code sign=true} 验签成功后写
 * {@code ActorType.OPENAPI} 与租户，{@code finally} 只清除本请求写入的槽。
 * 幂等在 Filter 内做 HTTP 快照，回放直接写响应，不进 chain。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class OpenApiFilter extends OncePerRequestFilter {

    private final OpenApiRegistry registry;
    private final OpenPolicyResolver policyResolver;
    private final SignatureService signatureService;
    private final ObjectProvider<RateLimitService> rateLimitService;
    private final ObjectProvider<IdempotencyService> idempotencyService;
    private final OpenAuditPublisher auditPublisher;

    /**
     * 构造注入。限流与幂等懒取，匿名路由不必在构造期绑定 Redis。
     *
     * @param registry           声明登记表
     * @param policyResolver     行为合成
     * @param signatureService   验签内核
     * @param rateLimitService   限流（可缺席——用到时 503）
     * @param idempotencyService 幂等（可缺席——用到时 503）
     * @param auditPublisher     审计
     */
    public OpenApiFilter(OpenApiRegistry registry, OpenPolicyResolver policyResolver,
                         SignatureService signatureService,
                         ObjectProvider<RateLimitService> rateLimitService,
                         ObjectProvider<IdempotencyService> idempotencyService,
                         OpenAuditPublisher auditPublisher) {
        this.registry = registry;
        this.policyResolver = policyResolver;
        this.signatureService = signatureService;
        this.rateLimitService = rateLimitService;
        this.idempotencyService = idempotencyService;
        this.auditPublisher = auditPublisher;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        OpenMatch match = registry.resolve(request);
        if (Objects.isNull(match)) {
            filterChain.doFilter(request, response);
            return;
        }
        OpenResolved resolved = policyResolver.resolve(match.annotation(), match.requestPath(), request.getMethod());
        String headerAppId = (Objects.isNull(request.getHeader(ProtectionConstants.HEADER_APP_ID)) || request.getHeader(ProtectionConstants.HEADER_APP_ID).trim().isEmpty() ? null : request.getHeader(ProtectionConstants.HEADER_APP_ID).trim());
        auditPublisher.openContext(headerAppId, resolved, match.requestPath(), request.getMethod(),
                request.getRemoteAddr());
        WriteScope wrote = new WriteScope();
        try {
            dispatch(request, response, filterChain, match, resolved, wrote);
        } catch (ServletException | IOException ex) {
            auditPublisher.recordRejection(ex);
            throw ex;
        } catch (RuntimeException ex) {
            auditPublisher.recordRejection(ex);
            throw ex;
        } finally {
            idempotency().abortIfPresent(wrote.lease);
            if (wrote.tenant) {
                TenantContext.clear();
            }
            if (wrote.identity) {
                ExecutionIdentityContext.clear();
            }
            auditPublisher.closeRequest();
        }
    }

    private void dispatch(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain,
                          OpenMatch match, OpenResolved resolved, WriteScope wrote)
            throws ServletException, IOException {
        if (!resolved.enabled()) {
            auditPublisher.recordRejection(new BusinessException(CoreExceptionCode.API_NOT_FOUND));
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (!resolved.sign() && resolved.idempotent()) {
            throw new FrameworkException(OpenReason.OPEN_POLICY_INVALID, "免签不能与幂等同时开启");
        }
        HttpServletRequest current = request;
        OpenApiBodyCachingRequest cached = null;
        if (resolved.sign() || resolved.idempotent()) {
            cached = new OpenApiBodyCachingRequest(request);
            if (cached.isOverflowed()) {
                throw new BusinessException(CoreExceptionCode.REQUEST_BODY_TOO_LARGE);
            }
            current = cached;
        }
        SignAppCredentials credentials = null;
        if (resolved.sign()) {
            credentials = verify(cached, match);
        }
        enforceRateLimit(response, resolved, credentials, match);
        if (resolved.idempotent()) {
            serveIdempotent(current, response, filterChain, match, resolved, cached, credentials, wrote);
            return;
        }
        establish(credentials, wrote);
        stamp(current, resolved, credentials);
        filterChain.doFilter(current, response);
        auditPublisher.recordSuccess();
    }

    private void serveIdempotent(HttpServletRequest current, HttpServletResponse response, FilterChain filterChain,
                                 OpenMatch match, OpenResolved resolved, OpenApiBodyCachingRequest cached,
                                 SignAppCredentials credentials, WriteScope wrote)
            throws ServletException, IOException {
        String rawKey = current.getHeader(OpenConstants.IDEMPOTENCY_KEY_HEADER);
        String bodyDigest = SignatureService.bodyDigest(cached.cachedBody());
        IdempotencyOutcome outcome = idempotencyService().begin(
                credentials.appId(), match.method(), match.pattern(), rawKey, bodyDigest);
        wrote.lease = outcome;
        establish(credentials, wrote);
        if (outcome.replay()) {
            writeReplay(response, outcome.replaySnapshot());
            wrote.lease = null;
            auditPublisher.recordSuccess();
            return;
        }
        stamp(current, resolved, credentials);
        OpenResponseBuffer buffer = new OpenResponseBuffer(response);
        filterChain.doFilter(current, buffer);
        idempotencyService().commit(outcome, buffer.status(), buffer.getContentType(), buffer.body(), bodyDigest);
        wrote.lease = null;
        auditPublisher.recordSuccess();
    }

    private SignAppCredentials verify(OpenApiBodyCachingRequest request, OpenMatch match) {
        String appId = (Objects.isNull(request.getHeader(ProtectionConstants.HEADER_APP_ID)) || request.getHeader(ProtectionConstants.HEADER_APP_ID).trim().isEmpty() ? null : request.getHeader(ProtectionConstants.HEADER_APP_ID).trim());
        String timestamp = request.getHeader(ProtectionConstants.HEADER_TIMESTAMP);
        String nonce = request.getHeader(ProtectionConstants.HEADER_NONCE);
        String signature = request.getHeader(ProtectionConstants.HEADER_SIGNATURE);
        if (Objects.isNull(appId) || (!StringUtils.hasText(timestamp)) || (!StringUtils.hasText(nonce)) || (!StringUtils.hasText(signature))) {
            throw new BusinessException(CoreExceptionCode.CLIENT_UNAUTHORIZED);
        }
        long parsedTimestamp;
        try {
            parsedTimestamp = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException ex) {
            throw new BusinessException(CoreExceptionCode.CLIENT_UNAUTHORIZED);
        }
        String uri = OpenSignUris.canonical(match.requestPath(), request.getQueryString());
        SignVerificationMaterial material = new SignVerificationMaterial(
                appId, parsedTimestamp, nonce.trim(), request.getMethod(), uri,
                SignatureService.bodyDigest(request.cachedBody()), signature.trim());
        return signatureService.verify(material).credentials();
    }

    private void enforceRateLimit(HttpServletResponse response, OpenResolved resolved,
                                  @Nullable SignAppCredentials credentials, OpenMatch match) {
        if (!resolved.rateLimit()) {
            return;
        }
        Integer qps = Objects.nonNull(resolved.qps())
                ? resolved.qps()
                : (Objects.isNull(credentials) ? null : credentials.rateLimitQps());
        if (Objects.isNull(qps)) {
            return;
        }
        if (qps == 0) {
            response.setHeader("Retry-After", "1");
            throw new BusinessException(CoreExceptionCode.TOO_MANY_REQUESTS);
        }
        String appId = Objects.isNull(credentials) ? OpenConstants.ANONYMOUS_APP_ID : credentials.appId();
        RateLimitService limiter = rateLimitService.getIfAvailable();
        if (Objects.isNull(limiter)) {
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
        if (!limiter.tryAcquire(OpenRateLimitKeys.key(appId, match.method(), match.pattern()),
                qps, Duration.ofSeconds(1))) {
            response.setHeader("Retry-After", "1");
            throw new BusinessException(CoreExceptionCode.TOO_MANY_REQUESTS);
        }
    }

    private void establish(@Nullable SignAppCredentials credentials, WriteScope wrote) {
        if (Objects.isNull(credentials)) {
            return;
        }
        ExecutionIdentityContext.set(ExecutionIdentity.builder()
                .actorType(ActorType.OPENAPI)
                .serviceUserId(credentials.serviceUserId())
                .build());
        wrote.identity = true;
        if (Objects.nonNull(credentials.tenantId())) {
            TenantContext.setTenantId(credentials.tenantId());
            wrote.tenant = true;
        }
    }

    private static void stamp(HttpServletRequest request, OpenResolved resolved,
                              @Nullable SignAppCredentials credentials) {
        request.setAttribute(OpenConstants.RESOLVED_ATTRIBUTE, resolved);
        if (Objects.nonNull(credentials)) {
            request.setAttribute(OpenConstants.APP_ID_ATTRIBUTE, credentials.appId());
            request.setAttribute(ProtectionConstants.SIGN_VERIFIED_ATTRIBUTE, Boolean.TRUE);
        }
    }

    private static void writeReplay(HttpServletResponse response, IdempotencySnapshot snapshot) throws IOException {
        response.setStatus(snapshot.status());
        if ((StringUtils.hasText(snapshot.contentType()))) {
            response.setContentType(snapshot.contentType());
        }
        byte[] body = Objects.isNull(snapshot.body()) ? new byte[0] : snapshot.body();
        response.setContentLength(body.length);
        if (body.length > 0) {
            response.getOutputStream().write(body);
        }
    }

    private IdempotencyService idempotencyService() {
        IdempotencyService service = idempotencyService.getIfAvailable();
        if (Objects.isNull(service)) {
            throw new BusinessException(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE);
        }
        return service;
    }

    /**
     * finally 里释放尚未提交的幂等锁；服务缺席时忽略。
     */
    private IdempotencyAbort idempotency() {
        return lease -> {
            IdempotencyService service = idempotencyService.getIfAvailable();
            if (Objects.nonNull(service)) {
                service.abort(lease);
            }
        };
    }

    @FunctionalInterface
    private interface IdempotencyAbort {
        void abortIfPresent(@Nullable IdempotencyOutcome lease);
    }

    /**
     * 本请求是否写入了租户 / 身份，以及尚未释放的幂等锁。
     */
    private static final class WriteScope {
        private boolean tenant;
        private boolean identity;
        private @Nullable IdempotencyOutcome lease;
    }
}
