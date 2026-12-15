package com.lvpb.scorpio.framework.protection.sign;

import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.cache.client.CacheStats;
import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import com.lvpb.scorpio.framework.protection.constant.ProtectionConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.core.type.TypeReference;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 错误签名不占 nonce；正确签名占一次；同 nonce 再验 401。拦截器在 verify 之后自己写租户。
 */
class SignatureNonceContractTest {

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @Test
    void badSignatureDoesNotConsumeNonce() {
        MemoryCache cache = new MemoryCache();
        SignatureService service = service(cache, 505L);
        long now = System.currentTimeMillis();
        SignVerificationMaterial material = material(now, "nonce-bad-0001", "/pay", "not-a-signature");
        assertThatThrownBy(() -> service.verify(material))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo(CoreExceptionCode.CLIENT_UNAUTHORIZED.code()));
        assertThat(cache.store).isEmpty();
        assertThat(TenantContext.getTenantId()).isNull();
    }

    @Test
    void goodSignatureConsumesNonceAndReplayIsRejected() {
        MemoryCache cache = new MemoryCache();
        SignatureService service = service(cache, null);
        long now = System.currentTimeMillis();
        String nonce = "nonce-good-0001";
        String digest = SignatureService.bodyDigest(new byte[0]);
        String signature = sign("app1", now, nonce, "POST", "/pay", digest, "secret-1");
        SignVerificationMaterial material = new SignVerificationMaterial(
                "app1", now, nonce, "POST", "/pay", digest, signature);
        assertThat(service.verify(material).credentials().appId()).isEqualTo("app1");
        assertThat(cache.store).hasSize(1);
        assertThatThrownBy(() -> service.verify(material))
                .isInstanceOfSatisfying(BusinessException.class, ex ->
                        assertThat(ex.getCode()).isEqualTo(CoreExceptionCode.CLIENT_UNAUTHORIZED.code()));
        assertThat(cache.store).hasSize(1);
    }

    @Test
    void interceptorInjectsTenantAndSkipsWhenAlreadyVerified() {
        MemoryCache cache = new MemoryCache();
        ScorpioProtectionProperties properties = properties();
        properties.getSign().getPaths().add("/pay");
        SignatureInterceptor interceptor = new SignatureInterceptor(service(cache, 505L), properties);
        long now = System.currentTimeMillis();
        String nonce = "nonce-itc-00001";
        String digest = SignatureService.bodyDigest(new byte[0]);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/pay");
        request.addHeader(ProtectionConstants.HEADER_APP_ID, "app1");
        request.addHeader(ProtectionConstants.HEADER_TIMESTAMP, String.valueOf(now));
        request.addHeader(ProtectionConstants.HEADER_NONCE, nonce);
        request.addHeader(ProtectionConstants.HEADER_SIGNATURE,
                sign("app1", now, nonce, "POST", "/pay", digest, "secret-1"));
        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isTrue();
        assertThat(TenantContext.getTenantId()).isEqualTo(505L);
        assertThat(cache.store).hasSize(1);

        TenantContext.clear();
        MockHttpServletRequest skipped = new MockHttpServletRequest("POST", "/pay");
        skipped.setAttribute(ProtectionConstants.SIGN_VERIFIED_ATTRIBUTE, Boolean.TRUE);
        assertThat(interceptor.preHandle(skipped, new MockHttpServletResponse(), new Object())).isTrue();
        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(cache.store).hasSize(1);
    }

    private static SignVerificationMaterial material(long now, String nonce, String uri, String signature) {
        return new SignVerificationMaterial(
                "app1", now, nonce, "POST", uri, SignatureService.bodyDigest(new byte[0]), signature);
    }

    private static SignatureService service(MemoryCache cache, Long tenantId) {
        SignAppProvider provider = id -> "app1".equals(id)
                ? new SignAppCredentials("app1", "secret-1", null, tenantId, 8L, null)
                : null;
        return new SignatureService(provider, cache, properties());
    }

    private static ScorpioProtectionProperties properties() {
        return new ScorpioProtectionProperties();
    }

    private static String sign(String appId, long timestamp, String nonce, String method, String uri,
                               String bodyDigest, String secretKey) {
        String canonical = appId + "\n" + timestamp + "\n" + nonce + "\n"
                + method + "\n" + uri + "\n" + bodyDigest;
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static final class MemoryCache implements CacheClient {
        private final Map<String, String> store = new ConcurrentHashMap<>();

        @Override
        public <T> T get(String cacheName, String key, Class<T> type, Supplier<T> loader) {
            return loader.get();
        }

        @Override
        public <T> T get(String cacheName, String key, TypeReference<T> type, Supplier<T> loader) {
            return loader.get();
        }

        @Override
        public <T> T get(String cacheName, String key, Class<T> type) {
            return null;
        }

        @Override
        public void put(String cacheName, String key, Object value) {
        }

        @Override
        public void evict(String cacheName, String key) {
        }

        @Override
        public void clear(String cacheName) {
        }

        @Override
        public void register(CacheDefinition definition) {
        }

        @Override
        public CacheClient withIdentity(Long tenantId, Long userId) {
            return this;
        }

        @Override
        public CacheClient withIdentity(Long tenantId, Long userId, Long orgId) {
            return this;
        }

        @Override
        public CacheClient forGlobal() {
            return this;
        }

        @Override
        public CacheStats stats(String cacheName) {
            return new CacheStats(0, 0, 0, 0, 0, 0);
        }

        @Override
        public String keyOf(String cacheName, String key) {
            return key;
        }

        @Override
        public boolean setIfAbsent(String key, String value, Duration ttl) {
            return store.putIfAbsent(key, value) == null;
        }

        @Override
        public void set(String key, String value, Duration ttl) {
            store.put(key, value);
        }

        @Override
        public String get(String key) {
            return store.get(key);
        }

        @Override
        public void delete(String key) {
            store.remove(key);
        }

        @Override
        public boolean expire(String key, Duration ttl) {
            return store.containsKey(key);
        }

        @Override
        public long increment(String key, Duration ttl) {
            return 1L;
        }
    }
}
