package com.lvpb.scorpio.framework.outbound.client;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.util.JsonUtils;
import com.lvpb.scorpio.framework.outbound.audit.OutboundAuditEvent;
import com.lvpb.scorpio.framework.outbound.audit.OutboundAuditPublisher;
import com.lvpb.scorpio.framework.outbound.config.ScorpioOutboundProperties;
import com.lvpb.scorpio.framework.outbound.constant.OutboundConstants;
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

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * OkHttp 出站客户端（29 号 Q2/Q5——场景复用实例 + Dns 钩子二次校验）。
 *
 * <p><b>防线链</b>（execute 内联全走——审计在调用栈内闭环零 ThreadLocal[P2-1]）：</p>
 * <ol>
 *   <li>场景断言（注册表内）+ URL 规范化（P1 清单）+ 白名单匹配与 DNS/BLOCKED（resolver）</li>
 *   <li>bulkhead 信号量 + 熔断放行判定（resilience）</li>
 *   <li>危险头过滤（Host/Content-Length/Connection/Upgrade/代理认证/X-Inner-Call +
 *       CRLF 注入拦截）+ 请求体大小校验</li>
 *   <li>签名器（supports 场景命中——只加头不碰链[Q7]）</li>
 *   <li>OkHttp 执行（场景复用实例；Dns 钩子连接前二次校验；禁代理禁重定向；
 *       池短 TTL[Q2/Q5]）+ 响应大小校验</li>
 *   <li>审计（内联 try/finally——拒绝也记[Q6]；URL 只记 path[Q6 红线]）</li>
 *   <li>结果分类记录（2xx/4xx/5xx——4xx 不计熔断失败[Q9]）</li>
 * </ol>
 *
 * @author lvpb
 */
public class OkHttpSecureOutboundClient implements SecureOutboundClient {

    /**
     * 危险请求头（不可被业务自定义注入——连接与代理语义归框架）
     */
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
     * 构造注入。
     *
     * @param properties      配置面
     * @param sceneRegistry   场景注册表
     * @param policyResolver  白名单裁决器
     * @param resilienceGuard 并发隔离与熔断
     * @param signers         签名器集（可空——无签名头）
     * @param secretProvider  密钥面（可空——签名器需要时判空）
     * @param auditPublisher  审计发布器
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
        this.signers = ObjectUtil.defaultIfNull(signers, List.of());
        this.secretProvider = secretProvider;
        this.auditPublisher = auditPublisher;
    }

    @Override
    public OutboundResponse execute(OutboundRequest request) {
        long startTime = System.currentTimeMillis();
        String method = StrUtil.blankToDefault(request.method(), "GET").toUpperCase();
        try {
            return dispatch(request, startTime);
        } catch (BusinessException rejection) {
            // 防线拒绝（白名单/SSRF/私网/明文/超限/隔离）——拒绝全记（Q6 防火墙 drop 语义）
            auditPublisher.recordRejection(startTime, request.scene(), method, null, rejection);
            throw rejection;
        } catch (Exception failure) {
            auditPublisher.recordFailure(startTime, request.scene(), method, null, failure);
            throw failure;
        }
    }

    private OutboundResponse dispatch(OutboundRequest request, long startTime) {
        // ① 场景断言（注册表内——未注册拒绝不进任何后续）
        sceneRegistry.assertRegistered(request.scene());
        String method = StrUtil.blankToDefault(request.method(), "GET").toUpperCase();
        // ② URL 规范化（P1 拒绝清单）+ 白名单/SSRF 裁决（Q1/Q3/Q5）
        OutboundUrlNormalizer.NormalizedTarget target =
                OutboundUrlNormalizer.normalize(request.url());
        ValidatedOutbound validated = policyResolver.validate(
                request.scene(), target, TenantContext.getTenantId());
        // ③ 并发隔离与熔断（Q9——按 scene；批 9 修正：④~⑦ 全路径 finally 释放信号量——
        // 原 acquire 后异常路径无 release，32 次失败即场景永久隔离[bulkhead 泄漏]）
        resilienceGuard.acquire(request.scene());
        try {
            // ④ 危险头过滤 + 体校验
            Map<String, String> safeHeaders = filterHeaders(request.headers());
            byte[] body = assertBodyWithinLimit(request.body());
            // ⑤ 签名（Q7——只加头；无命中=不加）
            applySigner(request.scene(), method, target, safeHeaders, body);
            // ⑥ 执行（场景复用实例——校验过的地址直连；IOException 转运行时统一由 execute 层记审计）
            OutboundResponse response;
            try {
                response = doExecute(request, request.scene(), method, target,
                        safeHeaders, body, request.timeout(), validated);
            } catch (IOException e) {
                resilienceGuard.recordFailure(request.scene());
                throw new IllegalStateException("出站执行失败: " + e.getMessage(), e);
            }
            // ⑦ 结果分类（Q9——4xx 不计失败；2xx 清计数；5xx 计失败）
            if (response.isSuccessful()) {
                resilienceGuard.recordSuccess(request.scene());
            } else if (response.statusCode() >= 500) {
                resilienceGuard.recordFailure(request.scene());
            }
            // 审计按状态分类（Q6 深化：2xx SUCCESS 采样/4xx REJECTED 全记/5xx FAILED 全记）
            auditPublisher.recordOutcome(startTime, request.scene(), method,
                    target, response.statusCode());
            return response;
        } finally {
            resilienceGuard.release(request.scene());
        }
    }

    /**
     * OkHttp 执行（以校验过的地址集直连——Dns 钩子返回已验证地址，防重绑定窗口）。
     */
    private OutboundResponse doExecute(OutboundRequest source, String scene, String method,
                                       OutboundUrlNormalizer.NormalizedTarget target,
                                       Map<String, String> headers, @Nullable byte[] body,
                                       @Nullable Duration requestTimeout, ValidatedOutbound validated) throws IOException {
        List<InetAddress> verified = validated.addresses();
        Dns dns = hostname -> {
            // 连接前二次校验（Q5——校验的 IP == 连接的 IP）：连接时刻重新分类
            for (InetAddress address : verified) {
                if (OutboundIpAddressClassifier.classify(address)
                        == OutboundIpAddressClassifier.AddressType.BLOCKED) {
                    throw new BusinessException(CoreExceptionCode.FORBIDDEN);
                }
            }
            return verified;
        };
        // 批 9 修正（P1-A）：场景缓存件不带 DNS——原 computeIfAbsent 捕获首个请求的 dns 闭包，
        // 同场景第二个不同 host 会连到第一个请求的 IP（跨请求地址串扰）。改为基础件缓存 +
        // 每请求 newBuilder().dns() 覆写（newBuilder 共享连接池/分发器——Q2 场景复用语义不损）
        OkHttpClient base = clientForScene(scene);
        Request.Builder builder = new Request.Builder()
                .url(buildUrl(target, source));
        headers.forEach(builder::header);
        RequestBody requestBody = ObjectUtil.isNull(body)
                ? ("GET".equals(method) || "HEAD".equals(method))
                        ? null
                        : RequestBody.create(null, StrUtil.NULL)
                : RequestBody.create(null, body);
        builder.method(method, requestBody);
        OkHttpClient.Builder variant = base.newBuilder().dns(dns);
        if (ObjectUtil.isNotNull(requestTimeout)) {
            // 请求级超时只能缩小（Q10——超过平台上限按上限）
            long effectiveMillis = Math.min(requestTimeout.toMillis(),
                    properties.getCallTimeout().toMillis());
            variant.callTimeout(effectiveMillis, TimeUnit.MILLISECONDS);
        }
        OkHttpClient effective = variant.build();
        try (Response response = effective.newCall(builder.build()).execute()) {
            byte[] responseBytes = readWithinLimit(response);
            Map<String, String> responseHeaders = new LinkedHashMap<>();
            Headers okHeaders = response.headers();
            for (String name : okHeaders.names()) {
                responseHeaders.put(name, okHeaders.get(name));
            }
            return new OutboundResponse(response.code(), responseHeaders, responseBytes);
        }
    }

    /**
     * 场景复用实例池（Q2——修 forge 每请求新建坑；池短 TTL 防连接复用绕 DNS 校验）。
     */
    private OkHttpClient clientForScene(String scene) {
        return clientsByScene.computeIfAbsent(scene, key -> buildClient());
    }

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
        String path = StrUtil.blankToDefault(target.path(), "/");
        StringBuilder url = new StringBuilder(target.scheme())
                .append("://").append(target.host());
        boolean defaultPort = ("https".equals(target.scheme()) && target.port() == 443)
                || ("http".equals(target.scheme()) && target.port() == 80);
        if (!defaultPort) {
            url.append(':').append(target.port());
        }
        url.append(path);
        // query：签名与审计均不入（Q6/P2-3）——但连接需要；重新拼装经 URI 分段透传
        int queryIndex = request.url().indexOf('?');
        if (queryIndex >= 0) {
            url.append(request.url(), queryIndex, request.url().length());
        }
        return url.toString();
    }

    /**
     * 危险头过滤（P1 清单——forge 同款：连接语义头归框架；CRLF 注入拦截）。
     */
    private Map<String, String> filterHeaders(@Nullable Map<String, String> customHeaders) {
        Map<String, String> safe = new LinkedHashMap<>();
        if (ObjectUtil.isNull(customHeaders)) {
            return safe;
        }
        customHeaders.forEach((name, value) -> {
            if (StrUtil.isBlank(name) || StrUtil.isBlank(value)) {
                return;
            }
            if (FORBIDDEN_HEADERS.stream().anyMatch(name::equalsIgnoreCase)) {
                return;
            }
            if (name.contains("\r") || name.contains("\n") || value.contains("\r") || value.contains("\n")) {
                throw new BusinessException(CoreExceptionCode.INVALID_PARAM);
            }
            safe.put(name, value);
        });
        return safe;
    }

    private byte @Nullable [] assertBodyWithinLimit(byte @Nullable [] body) {
        if (ObjectUtil.isNull(body)) {
            return null;
        }
        if (body.length > properties.getMaxRequestBytes()) {
            throw new BusinessException(CoreExceptionCode.BUSINESS_ERROR);
        }
        return body;
    }

    private byte @Nullable [] readWithinLimit(Response response) throws IOException {
        ResponseBody responseBody = response.body();
        if (ObjectUtil.isNull(responseBody)) {
            return null;
        }
        // 批 9 修正（P2-B）：流式限量读取——原 bytes() 先全量加载后校验（1GB 响应先吃满内存再拒）；
        // readNBytes(limit+1) 最多读 limit+1 字节即返回——超限即拒，内存占用恒 ≤ 上限+1
        byte[] bytes;
        try (java.io.InputStream in = responseBody.byteStream()) {
            bytes = in.readNBytes(properties.getMaxResponseBytes() + 1);
        }
        if (bytes.length > properties.getMaxResponseBytes()) {
            throw new BusinessException(CoreExceptionCode.BUSINESS_ERROR);
        }
        return bytes;
    }

    /**
     * 签名器应用（Q7——supports 场景命中即签；只加头不碰链）。
     */
    private void applySigner(String scene, String method, OutboundUrlNormalizer.NormalizedTarget target,
                             Map<String, String> headers, @Nullable byte[] body) {
        if (signers.isEmpty() || !properties.getSignedScenes().contains(scene)) {
            return;
        }
        for (OutboundRequestSigner signer : signers) {
            if (signer.supports(scene)) {
                signer.sign(scene, method, target, headers,
                        ObjectUtil.defaultIfNull(body, new byte[0]),
                        secretProvider);
                return;
            }
        }
    }
}
