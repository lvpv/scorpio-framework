package com.lvpb.scorpio.framework.open;

import com.lvpb.scorpio.framework.core.context.ActorType;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentity;
import com.lvpb.scorpio.framework.core.context.ExecutionIdentityContext;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.open.annotation.OpenApi;
import com.lvpb.scorpio.framework.open.audit.OpenAuditPublisher;
import com.lvpb.scorpio.framework.open.config.ScorpioOpenProperties;
import com.lvpb.scorpio.framework.open.constant.OpenConstants;
import com.lvpb.scorpio.framework.open.exception.OpenReason;
import com.lvpb.scorpio.framework.open.idempotency.IdempotencyKeys;
import com.lvpb.scorpio.framework.open.idempotency.IdempotencyService;
import com.lvpb.scorpio.framework.open.policy.OpenApiPolicyStore;
import com.lvpb.scorpio.framework.open.policy.OpenPolicyOverride;
import com.lvpb.scorpio.framework.open.policy.OpenPolicyResolver;
import com.lvpb.scorpio.framework.open.policy.OpenPolicySnapshot;
import com.lvpb.scorpio.framework.open.web.OpenApiFilter;
import com.lvpb.scorpio.framework.open.web.OpenApiRegistry;
import com.lvpb.scorpio.framework.open.web.OpenMatch;
import com.lvpb.scorpio.framework.open.web.OpenRateLimitKeys;
import com.lvpb.scorpio.framework.open.web.OpenSignUris;
import com.lvpb.scorpio.framework.open.web.OpenWhitelistPublisher;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import com.lvpb.scorpio.framework.protection.sign.SignAppCredentials;
import com.lvpb.scorpio.framework.protection.sign.SignVerificationMaterial;
import com.lvpb.scorpio.framework.protection.sign.SignVerificationResult;
import com.lvpb.scorpio.framework.protection.sign.SignatureService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPatternParser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * open 契约：路径变量不串方法、免签不写身份、拒绝仍审计、query/限流/幂等键、禁止 /**。
 */
class OpenContractTest {

    @AfterEach
    void clearContexts() {
        TenantContext.clear();
        ExecutionIdentityContext.clear();
    }

    @Test
    void pathVariableDoesNotCrossHttpMethods() throws Exception {
        StaticWebApplicationContext context = new StaticWebApplicationContext();
        context.getBeanFactory().registerSingleton("items", new ItemsController());
        context.refresh();
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setPatternParser(new PathPatternParser());
        mapping.setApplicationContext(context);
        mapping.afterPropertiesSet();

        ApplicationContext registryContext = mock(ApplicationContext.class);
        when(registryContext.getBeansOfType(RequestMappingHandlerMapping.class))
                .thenReturn(Map.of("mapping", mapping));
        OpenApiRegistry registry = new OpenApiRegistry(new ScorpioOpenProperties(), registryContext, empty());
        registry.collect();

        OpenMatch get = registry.resolve(parsed("GET", "/items/42"));
        OpenMatch post = registry.resolve(parsed("POST", "/items/42"));
        assertThat(get).isNotNull();
        assertThat(post).isNotNull();
        assertThat(get.pattern()).isEqualTo("/items/{id}");
        assertThat(post.pattern()).isEqualTo("/items/{id}");
        assertThat(get.annotation().sign()).isFalse();
        assertThat(post.annotation().sign()).isTrue();
        assertThat(get.requestPath()).isEqualTo("/items/42");
        assertThat(registry.requiresRedis()).isTrue();
    }

    @Test
    void anonymousRoutesDoNotRequireRedis() throws Exception {
        StaticWebApplicationContext context = new StaticWebApplicationContext();
        context.getBeanFactory().registerSingleton("ping", new PingController());
        context.refresh();
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setPatternParser(new PathPatternParser());
        mapping.setApplicationContext(context);
        mapping.afterPropertiesSet();
        ApplicationContext registryContext = mock(ApplicationContext.class);
        when(registryContext.getBeansOfType(RequestMappingHandlerMapping.class))
                .thenReturn(Map.of("mapping", mapping));
        OpenApiRegistry registry = new OpenApiRegistry(new ScorpioOpenProperties(), registryContext, empty());
        registry.collect();
        assertThat(registry.requiresRedis()).isFalse();
        OpenMatch ping = registry.resolve(parsed("GET", "/ping"));
        assertThat(ping.annotation().sign()).isFalse();
        assertThat(ping.annotation().rateLimit()).isFalse();
    }

    @Test
    void configuredDoubleStarFailsStartup() {
        ScorpioOpenProperties properties = new ScorpioOpenProperties();
        properties.setPaths(List.of("/open/**"));
        ApplicationContext context = mock(ApplicationContext.class);
        when(context.getBeansOfType(RequestMappingHandlerMapping.class)).thenReturn(Map.of());
        OpenApiRegistry registry = new OpenApiRegistry(properties, context, empty());
        assertThatThrownBy(registry::collect)
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(OpenReason.OPEN_POLICY_INVALID);
    }

    @Test
    void unsignedCallIgnoresAppIdAndDoesNotWriteIdentity() throws Exception {
        OpenApi annotation = methodApi("anonymous");
        OpenApiRegistry registry = mock(OpenApiRegistry.class);
        when(registry.resolve(any())).thenReturn(new OpenMatch("GET", "/ping", "/ping", annotation));
        SignatureService signature = mock(SignatureService.class);
        OpenAuditPublisher audit = mock(OpenAuditPublisher.class);
        OpenApiFilter filter = filter(registry, signature, audit);

        TenantContext.setTenantId(9L);
        ExecutionIdentityContext.set(ExecutionIdentity.builder()
                .actorType(ActorType.USER)
                .actorUserId(3L)
                .build());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/ping");
        request.addHeader(ProtectionConstants.HEADER_APP_ID, "guessed");

        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            assertThat(TenantContext.getTenantId()).isEqualTo(9L);
            assertThat(ExecutionIdentityContext.getActorType()).isEqualTo(ActorType.USER);
        });

        assertThat(TenantContext.getTenantId()).isEqualTo(9L);
        assertThat(ExecutionIdentityContext.getActorType()).isEqualTo(ActorType.USER);
        verify(signature, never()).verify(any());
        verify(audit).openContext(eq("guessed"), any(), eq("/ping"), eq("GET"), any());
        verify(audit).recordSuccess();
        verify(audit).closeRequest();
    }

    @Test
    void rejectedSignatureStillAuditsAndLeavesContextEmpty() throws Exception {
        OpenApi annotation = methodApi("signed");
        OpenApiRegistry registry = mock(OpenApiRegistry.class);
        when(registry.resolve(any())).thenReturn(
                new OpenMatch("POST", "/items/{id}", "/items/7", annotation));
        SignatureService signature = mock(SignatureService.class);
        when(signature.verify(any())).thenThrow(new BusinessException(CoreExceptionCode.CLIENT_UNAUTHORIZED));
        OpenAuditPublisher audit = mock(OpenAuditPublisher.class);
        OpenApiFilter filter = filter(registry, signature, audit);

        MockHttpServletRequest request = signedRequest("/items/7", "attacker");
        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            throw new AssertionError("验签失败不应进入业务");
        })).isInstanceOf(BusinessException.class);

        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(ExecutionIdentityContext.getIdentity()).isNull();
        org.mockito.InOrder order = inOrder(audit);
        order.verify(audit).openContext(eq("attacker"), any(), eq("/items/7"), eq("POST"), any());
        order.verify(audit).recordRejection(any());
        order.verify(audit).closeRequest();
    }

    @Test
    void verifiedCallWritesOpenApiIdentityAndCanonicalQueryThenClears() throws Exception {
        OpenApi annotation = methodApi("signed");
        OpenApiRegistry registry = mock(OpenApiRegistry.class);
        when(registry.resolve(any())).thenReturn(
                new OpenMatch("POST", "/items/{id}", "/items/7", annotation));
        SignatureService signature = mock(SignatureService.class);
        SignAppCredentials credentials = new SignAppCredentials("app-1", "secret", null, 7L, 99L, null);
        org.mockito.ArgumentCaptor<SignVerificationMaterial> captor =
                org.mockito.ArgumentCaptor.forClass(SignVerificationMaterial.class);
        when(signature.verify(captor.capture())).thenReturn(new SignVerificationResult(credentials, false));
        OpenAuditPublisher audit = mock(OpenAuditPublisher.class);
        OpenApiFilter filter = filter(registry, signature, audit);

        MockHttpServletRequest request = signedRequest("/items/7", "app-1");
        request.setQueryString("b=2&a=1");
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            assertThat(ExecutionIdentityContext.getActorType()).isEqualTo(ActorType.OPENAPI);
            assertThat(ExecutionIdentityContext.getIdentity().getServiceUserId()).isEqualTo(99L);
            assertThat(TenantContext.getTenantId()).isEqualTo(7L);
            assertThat(req.getAttribute(ProtectionConstants.SIGN_VERIFIED_ATTRIBUTE)).isEqualTo(Boolean.TRUE);
        });
        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(ExecutionIdentityContext.getIdentity()).isNull();
        assertThat(captor.getValue().uri()).isEqualTo("/items/7?a=1&b=2");
    }

    @Test
    void canonicalQueryIgnoresOrderAndChangesWithValue() {
        assertThat(OpenSignUris.canonical("/items/7", "b=2&a=1"))
                .isEqualTo(OpenSignUris.canonical("/items/7", "a=1&b=2"))
                .isEqualTo("/items/7?a=1&b=2");
        assertThat(OpenSignUris.canonical("/items/7", "a=2&b=2"))
                .isNotEqualTo(OpenSignUris.canonical("/items/7", "a=1&b=2"));
        assertThat(OpenSignUris.canonical("/items/7", null)).isEqualTo("/items/7");
    }

    @Test
    void rateLimitKeyContainsRoute() {
        String items = OpenRateLimitKeys.key("app-1", "get", "/items/{id}");
        String other = OpenRateLimitKeys.key("app-1", "GET", "/orders/{id}");
        assertThat(items).isEqualTo("scorpio:open:ratelimit:app-1:GET:/items/{id}");
        assertThat(items).isNotEqualTo(other);
        assertThat(items).contains("/items/{id}");
    }

    @Test
    void idempotencyScopeContainsRouteAndDetectsBodyConflict() {
        String left = IdempotencyKeys.redisKey("app-1", "POST", "/items/{id}", "idem-key1");
        String right = IdempotencyKeys.redisKey("app-1", "POST", "/orders/{id}", "idem-key1");
        String again = IdempotencyKeys.redisKey("app-1", "post", "/items/{id}", "idem-key1");
        assertThat(left).startsWith(OpenConstants.IDEMPOTENCY_KEY_PREFIX + "app-1:POST:/items/{id}:");
        assertThat(left).isEqualTo(again);
        assertThat(left).isNotEqualTo(right);
        assertThat(IdempotencyKeys.decide(null, "digest-a")).isEqualTo(IdempotencyKeys.Decision.EXECUTE);
        assertThat(IdempotencyKeys.decide("digest-a", "digest-a")).isEqualTo(IdempotencyKeys.Decision.REPLAY);
        assertThat(IdempotencyKeys.decide("digest-a", "digest-b")).isEqualTo(IdempotencyKeys.Decision.CONFLICT);
    }

    @Test
    void idempotencyWithoutRedisFailsClosed() {
        IdempotencyService service = new IdempotencyService(empty(), Duration.ofHours(24), Duration.ofSeconds(1));
        assertThatThrownBy(() -> service.begin("app-1", "POST", "/items/{id}", "idem-key1", "digest"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(CoreExceptionCode.MIDDLEWARE_UNAVAILABLE.code());
    }

    @Test
    void overlappingPolicyAndDoubleStarFailFast() {
        OpenApiPolicyStore duplicated = () -> List.of(
                row("/a", "GET"),
                row("/a", "GET"));
        assertThatThrownBy(() -> snapshot(duplicated).reloadStrict())
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(OpenReason.OPEN_POLICY_INVALID);

        OpenApiPolicyStore starred = () -> List.of(row("/**", null), row("/a", "GET"));
        assertThatThrownBy(() -> snapshot(starred).reloadStrict())
                .isInstanceOf(FrameworkException.class)
                .extracting(ex -> ((FrameworkException) ex).getReason())
                .isEqualTo(OpenReason.OPEN_POLICY_INVALID);
    }

    @Test
    void filterOrderSitsAfterIdentityFilter() throws Exception {
        Class<?> orders = Class.forName("com.lvpb.scorpio.framework.auth.constant.AuthFilterOrders");
        int identity = orders.getField("EXECUTE_IDENTITY").getInt(null);
        assertThat(OpenConstants.FILTER_ORDER).isEqualTo(identity + 10);
    }

    @Test
    void authDependencyIsOptionalAndRegistryDoesNotImplementContributor() throws Exception {
        String xml = Files.readString(Path.of("pom.xml"));
        int auth = xml.indexOf("scorpio-framework-auth");
        assertThat(auth).isPositive();
        int end = xml.indexOf("</dependency>", auth);
        assertThat(xml.substring(auth, end)).contains("<optional>true</optional>");
        String registry = Files.readString(Path.of(
                "src/main/java/com/lvpb/scorpio/framework/open/web/OpenApiRegistry.java"));
        assertThat(registry).doesNotContain("ExcludePathContributor");
    }

    private static OpenApiFilter filter(OpenApiRegistry registry, SignatureService signature,
                                        OpenAuditPublisher audit) {
        OpenPolicyResolver resolver = new OpenPolicyResolver(
                new OpenPolicySnapshot(empty(), empty(), Duration.ZERO));
        return new OpenApiFilter(registry, resolver, signature, empty(), empty(), audit);
    }

    private static OpenPolicySnapshot snapshot(OpenApiPolicyStore store) {
        return new OpenPolicySnapshot(of(store), empty(), Duration.ofSeconds(30));
    }

    private static OpenPolicyOverride row(String path, String method) {
        return new OpenPolicyOverride(path, method, null, null, null, null, null, null);
    }

    private static MockHttpServletRequest signedRequest(String path, String appId) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.addHeader(ProtectionConstants.HEADER_APP_ID, appId);
        request.addHeader(ProtectionConstants.HEADER_TIMESTAMP, String.valueOf(System.currentTimeMillis()));
        request.addHeader(ProtectionConstants.HEADER_NONCE, "nonce-open-0001");
        request.addHeader(ProtectionConstants.HEADER_SIGNATURE, "deadbeef");
        return request;
    }

    private static MockHttpServletRequest parsed(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        ServletRequestPathUtils.parseAndCache(request);
        return request;
    }

    private static OpenApi methodApi(String name) throws Exception {
        return OpenContractTest.class.getDeclaredMethod(name).getAnnotation(OpenApi.class);
    }

    @OpenApi(sign = false, rateLimit = false, idempotent = false, audit = true)
    void anonymous() {
    }

    @OpenApi(sign = true, rateLimit = false, idempotent = false, audit = true)
    void signed() {
    }

    private static <T> ObjectProvider<T> empty() {
        return new ObjectProvider<>() {
            @Override
            public Stream<T> stream() {
                return Stream.empty();
            }
        };
    }

    private static <T> ObjectProvider<T> of(T value) {
        return new ObjectProvider<>() {
            @Override
            public Stream<T> stream() {
                return Stream.of(value);
            }

            @Override
            public T getObject() {
                return value;
            }
        };
    }

    @RestController
    static class ItemsController {
        @OpenApi(sign = false, rateLimit = false, idempotent = false, audit = false)
        @GetMapping("/items/{id}")
        public void read() {
        }

        @OpenApi(sign = true, rateLimit = true, idempotent = false, audit = true)
        @PostMapping("/items/{id}")
        public void write() {
        }
    }

    @RestController
    static class PingController {
        @OpenApi(sign = false, rateLimit = false, idempotent = false, audit = false)
        @GetMapping("/ping")
        public void ping() {
        }
    }
}
