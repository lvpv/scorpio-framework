package com.lvpb.scorpio.framework.test.cache;

import com.lvpb.scorpio.framework.cache.definition.CacheDefinition;
import com.lvpb.scorpio.framework.cache.definition.CacheRegistry;
import com.lvpb.scorpio.framework.cache.exception.CacheReason;
import com.lvpb.scorpio.framework.cache.identity.CacheIdentity;
import com.lvpb.scorpio.framework.cache.key.CacheKeyResolver;
import com.lvpb.scorpio.framework.cache.store.CacheMode;
import com.lvpb.scorpio.framework.cache.identity.CacheScope;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.lang.reflect.Method;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * cache 模块单元测试（24 号批 6——mock 单元层：key 四段/身份三档/定义注册校验）
 *
 * @author lvpb
 */
class CacheUnitTests {

    private final CacheKeyResolver keyResolver = new CacheKeyResolver();
    private final ObjectMapper mapper = JsonMapper.builder().build();
    private final CacheRegistry registry = new CacheRegistry(null, "test-app", mapper);

    /**
     * Q6 四段 key：全局档身份段 + 摘要 16 hex。
     */
    @Test
    void globalScopeKeyHasGlobalSegment() throws Exception {
        CacheDefinition definition = testDefinition("t1", CacheScope.GLOBAL, Object.class);
        Method method = fixtureMethod("globalQuery");
        Optional<String> key = keyResolver.resolve(definition, CacheIdentity.GLOBAL_IDENTITY,
                method, new Object[]{"138"}, "");
        assertThat(key).isPresent();
        // 逻辑 key = global:{digest16}
        assertThat(key.orElseThrow()).startsWith("global:").hasSize("global:".length() + 16);
    }

    /**
     * Q6：TENANT 档身份段带租户 ID——t:1001。
     */
    @Test
    void tenantScopeKeyCarriesTenantSegment() throws Exception {
        CacheDefinition definition = testDefinition("t2", CacheScope.TENANT, Object.class);
        Method method = fixtureMethod("tenantQuery");
        Optional<String> key = keyResolver.resolve(definition,
                new CacheIdentity(1001L, null, null), method, new Object[]{"x"}, "");
        assertThat(key.orElseThrow()).startsWith("t:1001:");
    }

    /**
     * Q4：TENANT 缺租户 → empty（穿透——不缓存不降级共享）。
     */
    @Test
    void tenantScopeMissingIdentityPenetrates() throws Exception {
        CacheDefinition definition = testDefinition("t3", CacheScope.TENANT, Object.class);
        Method method = fixtureMethod("tenantQuery");
        Optional<String> key = keyResolver.resolve(definition,
                new CacheIdentity(null, null, null), method, new Object[]{}, "");
        assertThat(key).isEmpty();
    }

    /**
     * Q4：TENANT_USER 缺用户 → empty（穿透）。
     */
    @Test
    void tenantUserScopeMissingUserPenetrates() throws Exception {
        CacheDefinition definition = testDefinition("t4", CacheScope.TENANT_USER, Object.class);
        Method method = fixtureMethod("userQuery");
        Optional<String> key = keyResolver.resolve(definition,
                new CacheIdentity(1001L, null, null), method, new Object[]{}, "");
        assertThat(key).isEmpty();
    }

    /**
     * Q6：默认 key 材料含方法签名——同 cacheName 两个不同方法同参 key 不同（修 forge 撞 key 坑）。
     */
    @Test
    void defaultKeyMaterialIncludesMethodSignature() throws Exception {
        CacheDefinition definition = testDefinition("t5", CacheScope.GLOBAL, Object.class);
        Method methodA = fixtureMethod("methodA");
        Method methodB = fixtureMethod("methodB");
        Optional<String> keyA = keyResolver.resolve(definition, CacheIdentity.GLOBAL_IDENTITY,
                methodA, new Object[]{1L}, "");
        Optional<String> keyB = keyResolver.resolve(definition, CacheIdentity.GLOBAL_IDENTITY,
                methodB, new Object[]{1L}, "");
        assertThat(keyA).isPresent();
        assertThat(keyB).isPresent();
        assertThat(keyA).isNotEqualTo(keyB);
    }

    /**
     * Q6：显式 SpEL key——同方法不同参数 key 不同。
     */
    @Test
    void explicitSpelKeyVariesByParameter() throws Exception {
        CacheDefinition definition = testDefinition("t6", CacheScope.GLOBAL, Object.class);
        Method method = fixtureMethod("spelQuery");
        Optional<String> keyA = keyResolver.resolve(definition, CacheIdentity.GLOBAL_IDENTITY,
                method, new Object[]{"order_type"}, "#type");
        Optional<String> keyB = keyResolver.resolve(definition, CacheIdentity.GLOBAL_IDENTITY,
                method, new Object[]{"user_type"}, "#type");
        assertThat(keyA).isNotEqualTo(keyB);
    }

    /**
     * Q6：同参数同 key 摘要稳定（可重入定位）。
     */
    @Test
    void digestIsDeterministic() throws Exception {
        CacheDefinition definition = testDefinition("t7", CacheScope.GLOBAL, Object.class);
        Method method = fixtureMethod("stableQuery");
        Optional<String> keyA = keyResolver.resolve(definition, CacheIdentity.GLOBAL_IDENTITY,
                method, new Object[]{"a", 1}, "");
        Optional<String> keyB = keyResolver.resolve(definition, CacheIdentity.GLOBAL_IDENTITY,
                method, new Object[]{"a", 1}, "");
        assertThat(keyA).isEqualTo(keyB);
    }

    /**
     * Q5/Q7：同名全等定义幂等注册；不等抛 CACHE_DEFINITION_CONFLICT。
     */
    @Test
    void registerSameNameDifferentDefinitionConflicts() {
        registry.register(testDefinition("dup", CacheScope.GLOBAL, String.class));
        // 全等幂等
        registry.register(testDefinition("dup", CacheScope.GLOBAL, String.class));
        // scope 不同 → 冲突
        CacheDefinition conflicting = testDefinition("dup", CacheScope.TENANT, String.class);
        assertThatThrownBy(() -> registry.register(conflicting))
                .isInstanceOfSatisfying(FrameworkException.class, e ->
                        assertThat(e.getReason()).isEqualTo(CacheReason.CACHE_DEFINITION_CONFLICT));
    }

    /**
     * Q5：缓存名模式校验（非法名拒绝）。
     */
    @Test
    void registerInvalidNameRejected() {
        assertThatThrownBy(() -> registry.register(testDefinition("_bad!", CacheScope.GLOBAL, String.class)))
                .isInstanceOfSatisfying(FrameworkException.class, e ->
                        assertThat(e.getReason()).isEqualTo(CacheReason.CACHE_CONFIG_INVALID));
    }

    /**
     * Q3：MULTI localTtl > redisTtl 启动拒绝（防线三 fail-fast）。
     */
    @Test
    void multiModeLocalTtlExceedingRedisTtlRejected() {
        CacheDefinition bad = CacheDefinition.builder()
                .name("ttl-bad").scope(CacheScope.GLOBAL).mode(CacheMode.MULTI)
                .redisTtl(Duration.ofMinutes(1)).localTtl(Duration.ofMinutes(5))
                .localMaxSize(100).cacheNull(false).nullTtl(Duration.ofSeconds(30))
                .sync(true).valueType(String.class).build();
        assertThatThrownBy(() -> registry.register(bad))
                .isInstanceOfSatisfying(FrameworkException.class, e ->
                        assertThat(e.getReason()).isEqualTo(CacheReason.CACHE_CONFIG_INVALID));
    }

    /**
     * Q5：未注册名取运行时 fail-fast。
     */
    @Test
    void unregisteredNameRejected() {
        assertThatThrownBy(() -> registry.runtime("never-registered"))
                .isInstanceOfSatisfying(FrameworkException.class, e ->
                        assertThat(e.getReason()).isEqualTo(CacheReason.CACHE_NAME_UNREGISTERED));
    }

    /**
     * UNDEFINED 哨兵拒绝注册（仅方法覆盖位合法）。
     */
    @Test
    void undefinedScopeRejectedOnRegister() {
        assertThatThrownBy(() -> registry.register(testDefinition("undef", CacheScope.UNDEFINED, String.class)))
                .isInstanceOfSatisfying(FrameworkException.class, e ->
                        assertThat(e.getReason()).isEqualTo(CacheReason.CACHE_CONFIG_INVALID));
    }

    /**
     * 门面路径 key（业务 key 原文 digest——前缀段与摘要段结构）。
     */
    @Test
    void businessKeyResolvesWithDigest() {
        CacheDefinition definition = testDefinition("biz", CacheScope.TENANT, Object.class);
        Optional<String> key = keyResolver.resolveBusinessKey(definition,
                new CacheIdentity(7L, null, null), "type:order_status");
        assertThat(key.orElseThrow()).startsWith("t:7:").hasSize("t:7:".length() + 16);
    }

    /**
     * Q4-Ext：TENANT_USER_ORG 档身份段带 org——t:{t}:u:{u}:o:{o}。
     */
    @Test
    void tenantUserOrgScopeKeyCarriesOrgSegment() throws Exception {
        CacheDefinition definition = testDefinition("org1", CacheScope.TENANT_USER_ORG, Object.class);
        Method method = fixtureMethod("orgQuery");
        Optional<String> key = keyResolver.resolve(definition,
                new CacheIdentity(1001L, 88L, 505L), method, new Object[]{"x"}, "");
        assertThat(key.orElseThrow()).startsWith("t:1001:u:88:o:505:");
    }

    /**
     * Q4-Ext：缺激活组织 → empty（穿透——多组织视角不可猜）。
     */
    @Test
    void tenantUserOrgScopeMissingOrgPenetrates() throws Exception {
        CacheDefinition definition = testDefinition("org2", CacheScope.TENANT_USER_ORG, Object.class);
        Method method = fixtureMethod("orgQuery");
        Optional<String> key = keyResolver.resolve(definition,
                new CacheIdentity(1001L, 88L, null), method, new Object[]{}, "");
        assertThat(key).isEmpty();
    }

    /**
     * Q4-Ext：不同激活组织 = 不同缓存视角（切换组织互不污染）。
     */
    @Test
    void differentOrgYieldsDifferentKey() throws Exception {
        CacheDefinition definition = testDefinition("org3", CacheScope.TENANT_USER_ORG, Object.class);
        Method method = fixtureMethod("orgQuery");
        Optional<String> keyA = keyResolver.resolve(definition,
                new CacheIdentity(1001L, 88L, 505L), method, new Object[]{"x"}, "");
        Optional<String> keyB = keyResolver.resolve(definition,
                new CacheIdentity(1001L, 88L, 606L), method, new Object[]{"x"}, "");
        assertThat(keyA).isPresent();
        assertThat(keyB).isPresent();
        assertThat(keyA).isNotEqualTo(keyB);
    }

    /**
     * 锁键全段拼接（结构名:逻辑key:lock）。
     */
    @Test
    void lockKeyAppendsSuffix() {
        String lockKey = keyResolver.lockKey("scorpio:app:name", "t:7:abcdef");
        assertThat(lockKey).isEqualTo("scorpio:app:name:t:7:abcdef:lock");
    }

    /**
     * 泛型容器注册（TypeReference 声明路径——valueType 为 ParameterizedType）。
     */
    @Test
    void genericValueTypeRegisterable() {
        registry.register(CacheDefinition.builder()
                .name("generic").scope(CacheScope.GLOBAL).mode(CacheMode.LOCAL)
                .redisTtl(Duration.ofMinutes(30)).localTtl(Duration.ofSeconds(60))
                .localMaxSize(100).cacheNull(false).nullTtl(Duration.ofSeconds(30))
                .sync(true)
                .valueType(new tools.jackson.core.type.TypeReference<List<DictData>>() {
                }.getType())
                .build());
        assertThat(registry.registeredCount()).isGreaterThan(0);
    }

    private CacheDefinition testDefinition(String name, CacheScope scope, Class<?> valueType) {
        return CacheDefinition.builder()
                .name(name).scope(scope).mode(CacheMode.REDIS)
                .redisTtl(Duration.ofMinutes(30)).localTtl(Duration.ofSeconds(60))
                .localMaxSize(1000).cacheNull(false).nullTtl(Duration.ofSeconds(30))
                .sync(true).valueType(valueType).build();
    }

    private Method fixtureMethod(String name) throws NoSuchMethodException {
        return Fixtures.class.getDeclaredMethod(name, String.class);
    }

    /**
     * 反射夹具（方法签名参与 key 材料——同签名不同方法对照）。
     */
    private static class Fixtures {

        /**
         * 夹具 A。
         */
        void globalQuery(String param) {
        }

        /**
         * 夹具 B。
         */
        void tenantQuery(String param) {
        }

        /**
         * 夹具 C。
         */
        void userQuery(String param) {
        }

        /**
         * 夹具 D。
         */
        void methodA(String param) {
        }

        /**
         * 夹具 E。
         */
        void methodB(String param) {
        }

        /**
         * 夹具 F。
         */
        void spelQuery(String type) {
        }

        /**
         * 夹具 G。
         */
        void stableQuery(String param) {
        }

        /**
         * 夹具 H（org 档）。
         */
        void orgQuery(String param) {
        }
    }

    /**
     * 值类型泛型夹具（List&lt;DictData&gt; 保真验证注册用）。
     */
    private record DictData(String code, String label) {
    }
}
