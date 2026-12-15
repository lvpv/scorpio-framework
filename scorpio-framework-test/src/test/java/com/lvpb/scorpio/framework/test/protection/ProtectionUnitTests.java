package com.lvpb.scorpio.framework.test.protection;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import com.lvpb.scorpio.framework.protection.key.ProtectionKeyResolver;
import com.lvpb.scorpio.framework.protection.key.ProtectionScope;
import com.lvpb.scorpio.framework.protection.config.ScorpioProtectionProperties;
import com.lvpb.scorpio.framework.protection.sign.ConfigSignAppProvider;
import com.lvpb.scorpio.framework.protection.sign.SignAppCredentials;
import com.lvpb.scorpio.framework.protection.sign.SignAppProvider;
import com.lvpb.scorpio.framework.protection.sign.SignVerificationMaterial;
import com.lvpb.scorpio.framework.protection.sign.SignVerificationResult;
import com.lvpb.scorpio.framework.protection.sign.SignatureService;
import com.lvpb.scorpio.framework.cache.client.CacheClient;
import com.lvpb.scorpio.framework.core.context.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * protection 模块单元测试（25 号批 6——mock 单元层）
 *
 * @author lvpb
 */
class ProtectionUnitTests {

    private final ProtectionKeyResolver keyResolver = new ProtectionKeyResolver();
    private final ScorpioProtectionProperties properties = new ScorpioProtectionProperties();

    /**
     * 每用例后清租户上下文。
     */
    @AfterEach
    void clean() {
        TenantContext.clear();
    }

    // ==================== key 共享内核 ====================

    /**
     * 幂等键身份段：TENANT 档带 t:{tenantId}。
     */
    @Test
    void idempotentKeyCarriesTenantSegment() throws Exception {
        TenantContext.setTenantId(1001L);
        java.lang.reflect.Method method = Fixtures.class.getDeclaredMethod("biz", String.class);
        var key = keyResolver.resolveIdempotent(ProtectionScope.TENANT, method,
                new Object[]{"x"}, "");
        assertThat(key).isPresent();
        assertThat(key.orElseThrow()).startsWith("t:1001:");
    }

    /**
     * 身份缺失穿透：TENANT 档无租户 → empty（不防护不降级共享）。
     */
    @Test
    void idempotentKeyMissingTenantPenetrates() throws Exception {
        java.lang.reflect.Method method = Fixtures.class.getDeclaredMethod("biz", String.class);
        var key = keyResolver.resolveIdempotent(ProtectionScope.TENANT, method,
                new Object[]{"x"}, "");
        assertThat(key).isEmpty();
    }

    /**
     * 全局档幂等键段 "global"。
     */
    @Test
    void globalScopeKeyHasGlobalSegment() throws Exception {
        java.lang.reflect.Method method = Fixtures.class.getDeclaredMethod("biz", String.class);
        var key = keyResolver.resolveIdempotent(ProtectionScope.GLOBAL, method,
                new Object[]{"x"}, "");
        assertThat(key.orElseThrow()).startsWith("global:");
    }

    /**
     * 同参同摘要（确定性——可重入定位）。
     */
    @Test
    void keyDigestIsDeterministic() throws Exception {
        java.lang.reflect.Method method = Fixtures.class.getDeclaredMethod("biz", String.class);
        String keyA = keyResolver.resolve(method, new Object[]{"a", 1}, "");
        String keyB = keyResolver.resolve(method, new Object[]{"a", 1}, "");
        assertThat(keyA).isEqualTo(keyB);
    }

    /**
     * 不同方法不同摘要（方法签名参与材料）。
     */
    @Test
    void differentMethodYieldsDifferentKey() throws Exception {
        java.lang.reflect.Method methodA = Fixtures.class.getDeclaredMethod("biz", String.class);
        java.lang.reflect.Method methodB = Fixtures.class.getDeclaredMethod("other", String.class);
        String keyA = keyResolver.resolve(methodA, new Object[]{1L}, "");
        String keyB = keyResolver.resolve(methodB, new Object[]{1L}, "");
        assertThat(keyA).isNotEqualTo(keyB);
    }

    /**
     * HashMap 迭代序稳定性（forge SpelUtil 坑免疫——双排序 mapper）。
     */
    @Test
    void hashMapIterationOrderImmaterial() throws Exception {
        java.lang.reflect.Method method = Fixtures.class.getDeclaredMethod("biz", String.class);
        Map<String, String> mapA = new java.util.HashMap<>();
        mapA.put("b", "2");
        mapA.put("a", "1");
        mapA.put("c", "3");
        Map<String, String> mapB = new java.util.HashMap<>();
        mapB.put("c", "3");
        mapB.put("a", "1");
        mapB.put("b", "2");
        String keyA = keyResolver.resolve(method, new Object[]{mapA}, "");
        String keyB = keyResolver.resolve(method, new Object[]{mapB}, "");
        assertThat(keyA).isEqualTo(keyB);
    }

    /**
     * SpEL 求值失败上抛（fail-fast——forge 静默归一坑免疫）。
     */
    @Test
    void spelFailureThrows() throws Exception {
        java.lang.reflect.Method method = Fixtures.class.getDeclaredMethod("biz", String.class);
        // SpEL 语法错误（非法表达式——解析期失败上抛 fail-fast）
        assertThatThrownBy(() -> keyResolver.evaluateSpel("#param.upper(", method, new Object[]{""}))
                .isInstanceOf(Exception.class);
    }

    // ==================== 签名验签内核 ====================

    /**
     * 验签全通过。verify 不写 TenantContext，租户留给调用方。
     */
    @Test
    void validSignaturePassesWithoutInjectingTenant() {
        SignatureService service = signatureService(stubCache(), "app1", "secret-1", 505L);
        long now = System.currentTimeMillis();
        String nonce = "nonce-0123456789abcdef";
        String digest = SignatureService.bodyDigest("{}".getBytes());
        SignVerificationMaterial material = new SignVerificationMaterial(
                "app1", now, nonce, "POST", "/open/api/test", digest,
                sign("app1", now, nonce, "POST", "/open/api/test", digest, "secret-1"));
        SignVerificationResult result = service.verify(material);
        assertThat(result.tenantId()).isEqualTo(505L);
        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(result.tenantIdInjected()).isFalse();
    }

    /**
     * 签名错误拒 401。
     */
    @Test
    void invalidSignatureRejected() {
        SignatureService service = signatureService(stubCache(), "app1", "secret-1", null);
        long now = System.currentTimeMillis();
        SignVerificationMaterial material = new SignVerificationMaterial(
                "app1", now, "nonce-0123456789abcdef", "POST", "/open/api/test",
                SignatureService.bodyDigest(new byte[0]), "bad-signature-hex");
        assertThatThrownBy(() -> service.verify(material))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getCode()).isEqualTo(CoreExceptionCode.CLIENT_UNAUTHORIZED.code()));
    }

    /**
     * 时钟超窗拒 401。
     */
    @Test
    void timestampOutOfWindowRejected() {
        SignatureService service = signatureService(stubCache(), "app1", "secret-1", null);
        long stale = System.currentTimeMillis() - 10 * 60 * 1000L;
        SignVerificationMaterial material = new SignVerificationMaterial(
                "app1", stale, "nonce-0123456789abcdef", "POST", "/open/api/test",
                SignatureService.bodyDigest(new byte[0]), "whatever");
        assertThatThrownBy(() -> service.verify(material))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getCode()).isEqualTo(CoreExceptionCode.CLIENT_UNAUTHORIZED.code()));
    }

    /**
     * nonce 重放拒 401（SIGN_REPLAY 分码——与 INVALID 可观测分界）。
     */
    @Test
    void replayedNonceRejected() {
        CacheClient cache = stubCache();
        SignatureService service = signatureService(cache, "app1", "secret-1", null);
        long now = System.currentTimeMillis();
        String nonce = "nonce-replayed-0001";
        String sig = sign("app1", now, nonce, "POST", "/open/api/test",
                SignatureService.bodyDigest(new byte[0]), "secret-1");
        SignVerificationMaterial material = new SignVerificationMaterial(
                "app1", now, nonce, "POST", "/open/api/test",
                SignatureService.bodyDigest(new byte[0]), sig);
        service.verify(material);
        assertThatThrownBy(() -> service.verify(material))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getCode()).isEqualTo(CoreExceptionCode.CLIENT_UNAUTHORIZED.code()));
    }

    /**
     * 双密钥轮换窗：旧密钥（previousKey）也验得过。
     */
    @Test
    void previousKeyRotationWindowWorks() {
        CacheClient cache = stubCache();
        SignAppProvider provider = appId -> "app1".equals(appId)
                ? new SignAppCredentials("app1", "new-key", "old-key", null, null, null)
                : null;
        SignatureService service = new SignatureService(provider, cache, properties);
        long now = System.currentTimeMillis();
        String nonce = "nonce-rotate-00001";
        String digest = SignatureService.bodyDigest(new byte[0]);
        SignVerificationMaterial material = new SignVerificationMaterial(
                "app1", now, nonce, "POST", "/open/api/rotate", digest,
                sign("app1", now, nonce, "POST", "/open/api/rotate", digest, "old-key"));
        SignVerificationResult result = service.verify(material);
        assertThat(result).isNotNull();
    }

    /**
     * 未知 appId 拒 401。
     */
    @Test
    void unknownAppIdRejected() {
        SignatureService service = signatureService(stubCache(), "app1", "secret-1", null);
        long now = System.currentTimeMillis();
        SignVerificationMaterial material = new SignVerificationMaterial(
                "unknown-app", now, "nonce-0123456789", "POST", "/x",
                SignatureService.bodyDigest(new byte[0]), "whatever");
        assertThatThrownBy(() -> service.verify(material))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getCode()).isEqualTo(CoreExceptionCode.CLIENT_UNAUTHORIZED.code()));
    }

    /**
     * 登录用户调用签名接口保留原租户（不覆盖幂等语义）。
     */
    @Test
    void loggedInUserTenantNotOverwritten() {
        TenantContext.setTenantId(1001L);
        SignatureService service = signatureService(stubCache(), "app1", "secret-1", 505L);
        long now = System.currentTimeMillis();
        String nonce = "nonce-logged-001";
        String digest = SignatureService.bodyDigest(new byte[0]);
        SignVerificationMaterial material = new SignVerificationMaterial(
                "app1", now, nonce, "POST", "/open/api", digest,
                sign("app1", now, nonce, "POST", "/open/api", digest, "secret-1"));
        SignVerificationResult result = service.verify(material);
        assertThat(result.tenantIdInjected()).isFalse();
        assertThat(TenantContext.getTenantId()).isEqualTo(1001L);
    }

    // ==================== 配置面凭据 Provider ====================

    /**
     * ConfigSignAppProvider 配置面映射（含轮换/身份链字段）。
     */
    @Test
    void configProviderMapsFullCredentials() {
        ScorpioProtectionProperties props = new ScorpioProtectionProperties();
        ScorpioProtectionProperties.Sign.AppCredential credential =
                new ScorpioProtectionProperties.Sign.AppCredential();
        credential.setSecretKey("active-secret");
        credential.setPreviousKey("old-secret");
        credential.setTenantId(1001L);
        credential.setServiceUserId(88L);
        props.getSign().getApps().put("gateway-app", credential);
        ConfigSignAppProvider provider = new ConfigSignAppProvider(props);
        SignAppCredentials resolved = provider.findByAppId("gateway-app");
        assertThat(resolved).isNotNull();
        assertThat(resolved.activeKey()).isEqualTo("active-secret");
        assertThat(resolved.previousKey()).isEqualTo("old-secret");
        assertThat(resolved.tenantId()).isEqualTo(1001L);
        assertThat(resolved.serviceUserId()).isEqualTo(88L);
        assertThat(provider.findByAppId("unknown")).isNull();
    }

    // ==================== 设施 ====================

    private SignatureService signatureService(CacheClient cacheClient, String appId,
                                               String secretKey, Long tenantId) {
        SignAppProvider provider = id -> appId.equals(id)
                ? new SignAppCredentials(appId, secretKey, null, tenantId, null, null)
                : null;
        return new SignatureService(provider, cacheClient, properties);
    }

    private CacheClient stubCache() {
        Map<String, String> store = new ConcurrentHashMap<>();
        return new CacheClient() {
            @Override
            public <T> T get(String cacheName, String key, Class<T> type,
                             java.util.function.Supplier<T> loader) {
                return loader.get();
            }

            @Override
            public <T> T get(String cacheName, String key,
                              tools.jackson.core.type.TypeReference<T> type,
                              java.util.function.Supplier<T> loader) {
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
            public void register(com.lvpb.scorpio.framework.cache.definition.CacheDefinition definition) {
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
            public com.lvpb.scorpio.framework.cache.client.CacheStats stats(String cacheName) {
                return new com.lvpb.scorpio.framework.cache.client.CacheStats(0, 0, 0, 0, 0, 0);
            }

            @Override
            public String keyOf(String cacheName, String key) {
                return null;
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
                return true;
            }

            @Override
            public long increment(String key, Duration ttl) {
                String current = store.merge(key, "1",
                        (a, b) -> String.valueOf(Long.parseLong(a) + 1));
                return Long.parseLong(current);
            }
        };
    }

    private String sign(String appId, long timestamp, String nonce, String method, String uri,
                        String bodyDigest, String secretKey) {
        String canonical = appId + "\n" + timestamp + "\n" + nonce + "\n"
                + method + "\n" + uri + "\n" + bodyDigest;
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(
                    secretKey.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
            return java.util.HexFormat.of()
                    .formatHex(mac.doFinal(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * 反射夹具。
     */
    private static class Fixtures {

        /**
         * A。
         */
        void biz(String param) {
        }

        /**
         * B。
         */
        void other(String param) {
        }
    }
}
