package com.lvpb.scorpio.framework.outbound.client;

import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.outbound.audit.OutboundAuditPublisher;
import com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties;
import com.lvpb.scorpio.framework.outbound.exception.OutboundReason;
import com.lvpb.scorpio.framework.outbound.model.OutboundRequest;
import com.lvpb.scorpio.framework.outbound.model.OutboundResponse;
import com.lvpb.scorpio.framework.outbound.policy.OutboundPolicyResolver;
import com.lvpb.scorpio.framework.outbound.policy.ValidatedOutbound;
import com.lvpb.scorpio.framework.outbound.resilience.OutboundResilienceGuard;
import com.lvpb.scorpio.framework.outbound.scene.OutboundSceneRegistry;
import com.lvpb.scorpio.framework.outbound.security.OutboundIpAddressClassifier;
import com.lvpb.scorpio.framework.outbound.security.OutboundUrlNormalizer;
import com.lvpb.scorpio.framework.outbound.signer.OutboundRequestSigner;
import com.lvpb.scorpio.framework.outbound.signer.OutboundSecretProvider;
import okhttp3.ConnectionPool;
import okhttp3.Dns;
import okhttp3.Headers;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Proxy;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * OkHttp 出站客户端。
 *
 * <p>方法只允许 GET/HEAD/POST/PUT/PATCH/DELETE。DNS 回调的主机名必须与已裁定
 * 目标一致（忽略大小写），并复用校验过的地址。拒绝审计带上目标 host。
 * <b>不自动重试</b>：{@code retryOnConnectionFailure} 关闭，GET 和 HEAD 也不循环重放。</p>
 *
 * @author lvpb
 * @since 2026-12-02
 */
public class OkHttpSecureOutboundClient implements SecureOutboundClient {

    private static final Set<String> ALLOWED_METHODS = Set.of(
            "GET", "HEAD", "POST", "PUT", "PATCH", "DELETE");

    private static final List<String> FORBIDDEN_HEADERS = List.of(
            "Host", "Content-Length", "Transfer-Encoding", "Connection", "Upgrade",
            "Proxy-Authorization", "Proxy-Authenticate", "X-Inner-Call");

    private static final int POOL_TTL_MILLIS = 2000;

    private final ScorpioOutboundProperties properties;
    private final OutboundSceneRegistry sceneRegistry;
    private final OutboundPolicyResolver policyResolver;
    private final OutboundResilienceGuard resilienceGuard;
    private final List<OutboundRequestSigner> signers;
    private final @Nullable OutboundSecretProvider secretProvider;
    private final OutboundAuditPublisher auditPublisher;
    private final ConcurrentHashMap<String, OkHttpClient> clientsByScene = new ConcurrentHashMap<>();

    /**
     * @param properties      配置
     * @param sceneRegistry   场景
     * @param policyResolver 放行判断
     * @param resilienceGuard 隔离与熔断
     * @param signers         签名器，可空
     * @param secretProvider  密钥，可空
     * @param auditPublisher  审计
     */
    public OkHttpSecureOutboundClient(ScorpioOutboundProperties properties,
                                      OutboundSceneRegistry sceneRegistry,
                                      OutboundPolicyResolver policyResolver,
                                      OutboundResilienceGuard resilienceGuard,
                                      List<OutboundRequestSigner> signers,
                                      @Nullable OutboundSecretProvider secretProvider,
                                      OutboundAuditPublisher auditPublisher) {
        this.properties = properties;
        this.sceneRegistry = sceneRegistry;
        this.policyResolver = policyResolver;
        this.resilienceGuard = resilienceGuard;
        this.signers = Objects.isNull(signers) ? List.of() : signers;
        this.secretProvider = secretProvider;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 返回执行。
     *
     * @param request 请求
     * @return 结果
     */
    @Override
    public OutboundResponse execute(OutboundRequest request) {
        long startTime = System.currentTimeMillis();
        String scene = request.scene();
        String method = Objects.isNull(request.method()) ? "" : request.method();
        OutboundUrlNormalizer.NormalizedTarget target = null;
        try {
            sceneRegistry.assertRegistered(scene);
            target = OutboundUrlNormalizer.normalize(request.url());
            method = canonicalMethod(request.method());
            ValidatedOutbound validated = policyResolver.validate(
                    scene, target, TenantContext.getTenantId());
            return dispatch(request, method, target, validated, startTime);
        } catch (FrameworkException ex) {
            if (ex.getReason() == OutboundReason.OUTBOUND_CALL_FAILED) {
                auditPublisher.recordFailure(startTime, scene, method, target, ex);
            } else {
                auditPublisher.recordRejection(startTime, scene, method, target, ex);
            }
            throw ex;
        } catch (RuntimeException ex) {
            auditPublisher.recordFailure(startTime, scene, method, target, ex);
            throw ex;
        }
    }

    private OutboundResponse dispatch(OutboundRequest request, String method,
                                      OutboundUrlNormalizer.NormalizedTarget target,
                                      ValidatedOutbound validated, long startTime) {
        String scene = request.scene();
        resilienceGuard.acquire(scene);
        try {
            Map<String, String> safeHeaders = filterHeaders(request.headers());
            byte[] body = assertBodyWithinLimit(request.body());
            applySigner(scene, method, target, safeHeaders, body);
            OutboundResponse response;
            try {
                response = doExecute(request, scene, method, target, safeHeaders, body,
                        request.timeout(), validated);
            } catch (IOException ex) {
                resilienceGuard.recordFailure(scene);
                throw new FrameworkException(OutboundReason.OUTBOUND_CALL_FAILED, ex);
            }
            if (response.isSuccessful()) {
                resilienceGuard.recordSuccess(scene);
            } else if (response.statusCode() >= 500) {
                resilienceGuard.recordFailure(scene);
            }
            auditPublisher.recordOutcome(startTime, scene, method, target, response.statusCode());
            return response;
        } finally {
            resilienceGuard.release(scene);
        }
    }

    private OutboundResponse doExecute(OutboundRequest source, String scene, String method,
                                       OutboundUrlNormalizer.NormalizedTarget target,
                                       Map<String, String> headers, @Nullable byte[] body,
                                       @Nullable Duration requestTimeout,
                                       ValidatedOutbound validated) throws IOException {
        List<InetAddress> verified = validated.addresses();
        Dns dns = hostname -> {
            if (!OutboundUrlNormalizer.sameHost(hostname, target.host())) {
                throw new FrameworkException(OutboundReason.OUTBOUND_ADDRESS_BLOCKED);
            }
            for (InetAddress address : verified) {
                if (OutboundIpAddressClassifier.classify(address)
                        == OutboundIpAddressClassifier.AddressType.BLOCKED) {
                    throw new FrameworkException(OutboundReason.OUTBOUND_ADDRESS_BLOCKED);
                }
            }
            return List.copyOf(verified);
        };
        OkHttpClient base = clientForScene(scene);
        Request.Builder builder = new Request.Builder().url(buildUrl(target, source));
        headers.forEach(builder::header);
        RequestBody requestBody = Objects.isNull(body)
                ? ("GET".equals(method) || "HEAD".equals(method) ? null : RequestBody.create(new byte[0]))
                : RequestBody.create(body);
        builder.method(method, requestBody);
        OkHttpClient.Builder variant = base.newBuilder().dns(dns);
        if (Objects.nonNull(requestTimeout)) {
            long effectiveMillis = Math.min(requestTimeout.toMillis(), properties.getCallTimeout().toMillis());
            variant.callTimeout(effectiveMillis, TimeUnit.MILLISECONDS);
        }
        try (Response response = variant.build().newCall(builder.build()).execute()) {
            byte[] responseBytes = readWithinLimit(response);
            Map<String, String> responseHeaders = new LinkedHashMap<>();
            Headers okHeaders = response.headers();
            for (String name : okHeaders.names()) {
                responseHeaders.put(name, okHeaders.get(name));
            }
            return new OutboundResponse(response.code(), responseHeaders, responseBytes);
        }
    }

    private OkHttpClient clientForScene(String scene) {
        return clientsByScene.computeIfAbsent(scene, key -> buildClient());
    }

    /**
     * 场景复用的基础客户端。不跟随重定向，连接失败不重试。
     */
    private OkHttpClient buildClient() {
        return new OkHttpClient.Builder()
                .proxy(Proxy.NO_PROXY)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .connectTimeout(properties.getConnectTimeout())
                .readTimeout(properties.getReadTimeout())
                .writeTimeout(properties.getWriteTimeout())
                .callTimeout(properties.getCallTimeout())
                .connectionPool(new ConnectionPool(0, POOL_TTL_MILLIS, TimeUnit.MILLISECONDS))
                .build();
    }

    private String buildUrl(OutboundUrlNormalizer.NormalizedTarget target, OutboundRequest request) {
        String path = (!StringUtils.hasText(target.path()) ? "/" : target.path());
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        StringBuilder url = new StringBuilder(OutboundUrlNormalizer.origin(target)).append(path);
        int queryIndex = request.url().indexOf('?');
        if (queryIndex >= 0) {
            url.append(request.url(), queryIndex, request.url().length());
        }
        return url.toString();
    }

    private static String canonicalMethod(@Nullable String method) {
        if ((!StringUtils.hasText(method))) {
            throw new FrameworkException(OutboundReason.OUTBOUND_METHOD_REJECTED);
        }
        String canonical = method.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_METHODS.contains(canonical)) {
            throw new FrameworkException(OutboundReason.OUTBOUND_METHOD_REJECTED);
        }
        return canonical;
    }

    private Map<String, String> filterHeaders(@Nullable Map<String, String> customHeaders) {
        Map<String, String> safe = new LinkedHashMap<>();
        if (Objects.isNull(customHeaders)) {
            return safe;
        }
        customHeaders.forEach((name, value) -> {
            if ((!StringUtils.hasText(name)) || (!StringUtils.hasText(value))) {
                return;
            }
            if (FORBIDDEN_HEADERS.stream().anyMatch(name::equalsIgnoreCase)) {
                return;
            }
            if (name.contains("\r") || name.contains("\n") || value.contains("\r") || value.contains("\n")) {
                throw new FrameworkException(OutboundReason.OUTBOUND_HEADER_REJECTED);
            }
            safe.put(name, value);
        });
        return safe;
    }

    private byte @Nullable [] assertBodyWithinLimit(byte @Nullable [] body) {
        if (Objects.isNull(body)) {
            return null;
        }
        if (body.length > properties.getMaxRequestBytes()) {
            throw new FrameworkException(OutboundReason.OUTBOUND_REQUEST_TOO_LARGE);
        }
        return body;
    }

    private byte @Nullable [] readWithinLimit(Response response) throws IOException {
        ResponseBody responseBody = response.body();
        if (Objects.isNull(responseBody)) {
            return null;
        }
        byte[] bytes;
        try (InputStream in = responseBody.byteStream()) {
            bytes = in.readNBytes(properties.getMaxResponseBytes() + 1);
        }
        if (bytes.length > properties.getMaxResponseBytes()) {
            throw new FrameworkException(OutboundReason.OUTBOUND_RESPONSE_TOO_LARGE);
        }
        return bytes;
    }

    private void applySigner(String scene, String method, OutboundUrlNormalizer.NormalizedTarget target,
                             Map<String, String> headers, @Nullable byte[] body) {
        if (signers.isEmpty() || !properties.getSignedScenes().contains(scene)) {
            return;
        }
        for (OutboundRequestSigner signer : signers) {
            if (signer.supports(scene)) {
                signer.sign(scene, method, target, headers,
                        Objects.isNull(body) ? new byte[0] : body,
                        secretProvider);
                return;
            }
        }
    }
}
