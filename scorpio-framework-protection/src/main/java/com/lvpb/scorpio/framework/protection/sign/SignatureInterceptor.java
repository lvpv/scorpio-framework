package com.lvpb.scorpio.framework.protection.sign;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.protection.annotation.Signature;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.List;
import java.util.Objects;

/**
 * 签名验签 Interceptor（三形态汇合点）
 *
 * <p><b>受签判定</b>（HandlerInterceptor——能同时看路径与注解，优于裸 Filter）：
 * {@code 路径域命中（sign.paths AntPath 匹配且不命中 exclude） || HandlerMethod
 * 方法/类有 @Signature}——任一命中即验签，一次通过。</p>
 *
 * <p><b>协议端点免疫</b>：sign.paths 默认空——opt-in，
 * /sso/*、/oauth2/* 天然不在域内；exclude-paths 域内豁免。</p>
 *
 * <p><b>body 读取</b>：multipart（文件上传）不验签直接放行（multipart body
 * 的 digest 计算复杂且开放接口少见文件上传——后续需求再补）。</p>
 *
 * <p><b>fail-closed</b>：Redis/凭据层 503；401 语义由
 * {@link SignatureService} 抛出（web 层全局异常处理转译 HTTP 状态）。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
public class SignatureInterceptor implements HandlerInterceptor {

    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private final SignatureService signatureService;
    private final ScorpioProtectionProperties properties;

    /**
     * 构造注入。
     *
     * @param signatureService 验签内核
     * @param properties       配置面（paths/exclude）
     */
    public SignatureInterceptor(SignatureService signatureService,
                                ScorpioProtectionProperties properties) {
        this.signatureService = signatureService;
        this.properties = properties;
    }

    /**
     * 受签判定 + 验签（一次通过——per-request）。
     *
     * @param request  请求
     * @param response 响应
     * @param handler   处理器（HandlerMethod 或静态资源）
     * @return true 放行（未受签或验签通过）
     */
    @Override
    public boolean preHandle(@org.jspecify.annotations.NonNull HttpServletRequest request,
                              @org.jspecify.annotations.NonNull HttpServletResponse response,
                              @org.jspecify.annotations.NonNull Object handler) {
        if (Boolean.TRUE.equals(request.getAttribute(ProtectionConstants.SIGN_VERIFIED_ATTRIBUTE))) {
            return true;
        }
        if (!requiresSignature(request, handler)) {
            return true;
        }
        SignVerificationResult result = signatureService.verify(extractMaterial(request));
        injectTenant(result);
        return true;
    }

    /**
     * 验签成功后的租户注入（verify 本身不写上下文）。已有租户不覆盖。
     */
    private void injectTenant(SignVerificationResult result) {
        if (Objects.nonNull(result.tenantId()) && Objects.isNull(TenantContext.getTenantId())) {
            TenantContext.setTenantId(result.tenantId());
        }
    }

    private boolean requiresSignature(HttpServletRequest request, Object handler) {
        // ① 路径域（opt-in——默认空不拦任何路径）
        if (matchesPathDomain(request)) {
            return true;
        }
        // ② 注解（方法/类级——@Signature）
        if (handler instanceof HandlerMethod handlerMethod) {
            if (Objects.nonNull(AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getMethod(), Signature.class))) {
                return true;
            }
            return Objects.nonNull(AnnotatedElementUtils.findMergedAnnotation(
                    handlerMethod.getBeanType(), Signature.class));
        }
        return false;
    }

    private boolean matchesPathDomain(HttpServletRequest request) {
        String uri = request.getRequestURI();
        List<String> paths = properties.getSign().getPaths();
        if (paths.isEmpty()) {
            return false;
        }
        for (String pattern : paths) {
            if (PATH_MATCHER.match(pattern, uri)) {
                for (String exclude : properties.getSign().getExcludePaths()) {
                    if (PATH_MATCHER.match(exclude, uri)) {
                        return false;
                    }
                }
                return true;
            }
        }
        return false;
    }

    private SignVerificationMaterial extractMaterial(HttpServletRequest request) {
        // multipart（文件上传）不验签——返回 null 拒（请求头无签名语义）
        String contentType = request.getContentType();
        if (Objects.nonNull(contentType) && contentType.toLowerCase(java.util.Locale.ROOT).contains("multipart/")) {
            throw new com.lvpb.scorpio.framework.core.exception.BusinessException(
                    com.lvpb.scorpio.framework.core.exception.CoreExceptionCode.CLIENT_UNAUTHORIZED);
        }
        // body 摘要（ContentCachingRequestWrapper 由装配层注册的 Filter 提供；
        // 无 Filter（非 web 全装配场景）时 body 可能为空——digest 空串，
        // 由调用方（网关/Interceptor 装配层）保证 wrapper 在场）
        byte[] body = readBody(request);
        return new SignVerificationMaterial(
                request.getHeader(com.lvpb.scorpio.framework.protection.constant.ProtectionConstants.HEADER_APP_ID),
                parseTimestamp(request.getHeader(
                        com.lvpb.scorpio.framework.protection.constant.ProtectionConstants.HEADER_TIMESTAMP)),
                request.getHeader(com.lvpb.scorpio.framework.protection.constant.ProtectionConstants.HEADER_NONCE),
                request.getMethod(),
                request.getRequestURI(),
                SignatureService.bodyDigest(body),
                request.getHeader(com.lvpb.scorpio.framework.protection.constant.ProtectionConstants.HEADER_SIGNATURE));
    }

    private @Nullable byte[] readBody(HttpServletRequest request) {
        if (request instanceof org.springframework.web.util.ContentCachingRequestWrapper wrapper) {
            return wrapper.getContentAsByteArray();
        }
        // 无 wrapper——已消费流不可重读，返回空（Interceptor 只做头验签——
        // 严格 body 验签场景应经 openapi 网关编程消费 verify(material)）
        return new byte[0];
    }

    private long parseTimestamp(@Nullable String timestampHeader) {
        if (!StringUtils.hasText(timestampHeader)) {
            throw new com.lvpb.scorpio.framework.core.exception.BusinessException(
                    com.lvpb.scorpio.framework.core.exception.CoreExceptionCode.CLIENT_UNAUTHORIZED);
        }
        try {
            return Long.parseLong(timestampHeader.trim());
        } catch (NumberFormatException e) {
            throw new com.lvpb.scorpio.framework.core.exception.BusinessException(
                    com.lvpb.scorpio.framework.core.exception.CoreExceptionCode.CLIENT_UNAUTHORIZED);
        }
    }
}