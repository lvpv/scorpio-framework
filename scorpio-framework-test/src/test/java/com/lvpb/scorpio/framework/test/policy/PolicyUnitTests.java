package com.lvpb.scorpio.framework.test.policy;

import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.policy.web.PolicyFilter;
import com.lvpb.scorpio.framework.policy.model.PolicyOverride;
import com.lvpb.scorpio.framework.policy.model.PolicyStore;
import com.lvpb.scorpio.framework.policy.resolve.PolicyOverrideValidator;
import com.lvpb.scorpio.framework.policy.resolve.PolicyResolver;
import com.lvpb.scorpio.framework.policy.snapshot.PolicySnapshot;
import com.lvpb.scorpio.framework.policy.model.PolicyState;
import com.lvpb.scorpio.framework.policy.web.RequestPolicyContext;
import com.lvpb.scorpio.framework.policy.model.ResolvedPolicy;
import com.lvpb.scorpio.framework.policy.config.ScorpioPolicyProperties;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * policy 模块单元测试（26 号批 5——mock 单元层）
 *
 * <p><b>匹配器穷举</b>（Q4——修 forge 坑①"ALL 永不匹配"：ALL/精确/通配交叉
 * 全测 + 四档确定性排序）；<b>字段级 INHERIT 合并</b>（Q2）；<b>溯源</b>；
 * <b>安全红线</b>（Q4）；<b>Filter 契约</b>（归一化/共读/收尾）。</p>
 *
 * @author lvpb
 */
class PolicyUnitTests {

    private final ScorpioPolicyProperties properties = new ScorpioPolicyProperties();
    private final PolicyResolver resolver = new PolicyResolver(properties);

    /**
     * 每用例后清策略上下文（ThreadLocal 是 JVM 级污染源——防串扰后续用例）。
     */
    @AfterEach
    void clean() {
        RequestPolicyContext.clear();
    }

    // ==================== 匹配器穷举（修 forge 坑①） ====================

    /**
     * ALL 方法通配任意 HTTP 方法（坑①现场：forge equalsIgnoreCase 字面比较致 ALL 行永不匹配）。
     */
    @Test
    void allMethodMatchesAnyHttpMethod() {
        PolicyOverride row = override("/api/open", "ALL", 2, 0, 0, 0, 0);
        assertThat(resolver.resolve("/api/open", "GET", List.of(row)).auth()).isFalse();
        assertThat(resolver.resolve("/api/open", "POST", List.of(row)).auth()).isFalse();
        assertThat(resolver.resolve("/api/open", "DELETE", List.of(row)).auth()).isFalse();
    }

    /**
     * 小写 "all" 归一化后同样通配（大小写不敏感）。
     */
    @Test
    void lowercaseAllAlsoMatches() {
        PolicyOverride row = override("/api/open", "all", 2, 0, 0, 0, 0);
        assertThat(resolver.resolve("/api/open", "PUT", List.of(row)).auth()).isFalse();
    }

    /**
     * null 方法等价 ALL（宽松构造兼容）。
     */
    @Test
    void nullMethodTreatedAsAll() {
        PolicyOverride row = override("/api/open", null, 2, 0, 0, 0, 0);
        assertThat(resolver.resolve("/api/open", "GET", List.of(row)).auth()).isFalse();
    }

    /**
     * 精确方法不匹配他方法（行被跳过→走默认）。
     */
    @Test
    void exactMethodMismatchSkipsRow() {
        PolicyOverride row = override("/api/open", "GET", 2, 0, 0, 0, 0);
        ResolvedPolicy resolved = resolver.resolve("/api/open", "POST", List.of(row));
        assertThat(resolved.auth()).isTrue();
        assertThat(resolved.authSource()).isEqualTo(ResolvedPolicy.DimensionSource.DEFAULT);
    }

    /**
     * 精确路径优先于通配路径（Q4——正反两种 Store 返回序均同结果，证序无关）。
     */
    @Test
    void exactPathBeatsWildcard() {
        PolicyOverride wildcard = override("/api/**", "ALL", 2, 0, 0, 0, 0);
        PolicyOverride exact = override("/api/exact", "ALL", 1, 0, 0, 0, 0);
        assertThat(resolver.resolve("/api/exact", "GET", List.of(wildcard, exact)).auth()).isTrue();
        assertThat(resolver.resolve("/api/exact", "GET", List.of(exact, wildcard)).auth()).isTrue();
    }

    /**
     * Ant 通配覆盖嵌套路径。
     */
    @Test
    void antWildcardCoversNestedPath() {
        PolicyOverride row = override("/api/**", "ALL", 2, 0, 0, 0, 0);
        assertThat(resolver.resolve("/api/a/b/c", "GET", List.of(row)).auth()).isFalse();
    }

    /**
     * 四档确定性排序：精确+精确 &gt; 精确+ALL &gt; 通配+精确 &gt; 通配+ALL
     * （乱序输入同结果——消除 Store 返回序隐性歧义）。
     */
    @Test
    void rankDeterminismUnderShuffledOrder() {
        PolicyOverride exactAll = override("/api/x", "ALL", 2, 0, 0, 0, 0);
        PolicyOverride wildcardExact = override("/api/**", "GET", 1, 0, 0, 0, 0);
        PolicyOverride exactExact = override("/api/x", "GET", 1, 0, 0, 0, 0);
        // 乱序 1：精确+精确最后——仍胜
        assertThat(resolver.resolve("/api/x", "GET", Arrays.asList(exactAll, wildcardExact, exactExact)).auth()).isTrue();
        // 乱序 2：精确+精确最前——仍胜
        assertThat(resolver.resolve("/api/x", "GET", Arrays.asList(exactExact, exactAll, wildcardExact)).auth()).isTrue();
    }

    /**
     * 精确路径+ALL 胜通配路径+精确方法（路径特异性主导——冻结语义"精确路径优先"）。
     */
    @Test
    void exactPathAllBeatsWildcardExactMethod() {
        PolicyOverride exactAll = override("/api/x", "ALL", 2, 0, 0, 0, 0);
        PolicyOverride wildcardExact = override("/api/**", "GET", 1, 0, 0, 0, 0);
        ResolvedPolicy resolved = resolver.resolve("/api/x", "GET", List.of(wildcardExact, exactAll));
        assertThat(resolved.auth()).isFalse();
        assertThat(resolved.matchedPath()).isEqualTo("/api/x");
    }

    /**
     * 无匹配行 → 全默认 + 溯源全 DEFAULT + matchedPath null（DB 零行合法态）。
     */
    @Test
    void noMatchYieldsAllDefaults() {
        properties.getDefaults().setAuth(false);
        PolicyOverride row = override("/other/**", "ALL", 1, 0, 0, 0, 0);
        ResolvedPolicy resolved = resolver.resolve("/api/none", "GET", List.of(row));
        assertThat(resolved.auth()).isFalse();
        assertThat(resolved.tenant()).isTrue();
        assertThat(resolved.rateLimit()).isFalse();
        assertThat(resolved.encrypt()).isFalse();
        assertThat(resolved.log()).isFalse();
        assertThat(resolved.authSource()).isEqualTo(ResolvedPolicy.DimensionSource.DEFAULT);
        assertThat(resolved.tenantSource()).isEqualTo(ResolvedPolicy.DimensionSource.DEFAULT);
        assertThat(resolved.rateLimitSource()).isEqualTo(ResolvedPolicy.DimensionSource.DEFAULT);
        assertThat(resolved.matchedPath()).isNull();
        assertThat(resolved.normalizedUri()).isEqualTo("/api/none");
    }

    /**
     * Store 返回集含 null 元素防御跳过（fail-safe）。
     */
    @Test
    void nullElementInListDefensivelySkipped() {
        PolicyOverride row = override("/api/open", "ALL", 2, 0, 0, 0, 0);
        ResolvedPolicy resolved = resolver.resolve("/api/open", "GET", Arrays.asList(null, row));
        assertThat(resolved.auth()).isFalse();
    }

    // ==================== 字段级 INHERIT 合并（Q2） ====================

    /**
     * 行存在但仅 auth 覆盖：其余字段 INHERIT 走默认（修 forge"全字段必填"坑）。
     */
    @Test
    void fieldLevelInheritMerge() {
        PolicyOverride row = override("/api/anon", "ALL", 2, 0, 0, 0, 0);
        ResolvedPolicy resolved = resolver.resolve("/api/anon", "GET", List.of(row));
        assertThat(resolved.auth()).isFalse();
        assertThat(resolved.authSource()).isEqualTo(ResolvedPolicy.DimensionSource.OVERRIDE);
        assertThat(resolved.tenant()).isTrue();
        assertThat(resolved.tenantSource()).isEqualTo(ResolvedPolicy.DimensionSource.DEFAULT);
        assertThat(resolved.encrypt()).isFalse();
        assertThat(resolved.log()).isFalse();
    }

    /**
     * QPS 仅随覆盖行生效：rateLimit=ENABLE 行携带 QPS/Burst。
     */
    @Test
    void qpsCarriedWhenRateLimitEnabledOnRow() {
        PolicyOverride row = new PolicyOverride("/api/hot", "ALL",
                PolicyState.INHERIT, PolicyState.INHERIT, PolicyState.ENABLE,
                PolicyState.INHERIT, PolicyState.INHERIT, 50, 100);
        ResolvedPolicy resolved = resolver.resolve("/api/hot", "POST", List.of(row));
        assertThat(resolved.rateLimit()).isTrue();
        assertThat(resolved.rateLimitSource()).isEqualTo(ResolvedPolicy.DimensionSource.OVERRIDE);
        assertThat(resolved.rateLimitQps()).isEqualTo(50);
        assertThat(resolved.rateLimitBurst()).isEqualTo(100);
    }

    /**
     * QPS 不随默认生效：rateLimit=INHERIT（行携带 QPS 也无效）+ 默认开 → QPS null
     * （protection 消费方回落自有注解默认——Q5 表值优先语义）。
     */
    @Test
    void qpsNullWhenRateLimitInheritsDefault() {
        properties.getDefaults().setRateLimit(true);
        PolicyOverride row = new PolicyOverride("/api/hot", "ALL",
                PolicyState.INHERIT, PolicyState.INHERIT, PolicyState.INHERIT,
                PolicyState.INHERIT, PolicyState.INHERIT, 50, 100);
        ResolvedPolicy resolved = resolver.resolve("/api/hot", "POST", List.of(row));
        assertThat(resolved.rateLimit()).isTrue();
        assertThat(resolved.rateLimitSource()).isEqualTo(ResolvedPolicy.DimensionSource.DEFAULT);
        assertThat(resolved.rateLimitQps()).isNull();
        assertThat(resolved.rateLimitBurst()).isNull();
    }

    /**
     * 便捷判断三件套：needAuth/needTenant/needRateLimit。
     */
    @Test
    void convenienceAccessors() {
        PolicyOverride row = new PolicyOverride("/api/mix", "GET",
                PolicyState.DISABLE, PolicyState.DISABLE, PolicyState.ENABLE,
                PolicyState.ENABLE, PolicyState.ENABLE, 10, 20);
        ResolvedPolicy resolved = resolver.resolve("/api/mix", "GET", List.of(row));
        assertThat(resolved.needAuth()).isFalse();
        assertThat(resolved.needTenant()).isFalse();
        assertThat(resolved.needRateLimit()).isTrue();
        assertThat(resolved.encrypt()).isTrue();
        assertThat(resolved.log()).isTrue();
    }

    // ==================== 安全红线 + 格式校验（Q4） ====================

    /**
     * 红线：/** 与 /* 路径不可将 auth 置 DISABLE（含尾斜杠归一化——拒绝写入）。
     */
    @Test
    void wildcardRootAuthDisableForbidden() {
        for (String path : new String[]{"/**", "/*", "/**/"}) {
            PolicyOverride row = new PolicyOverride(path, "ALL",
                    PolicyState.DISABLE, PolicyState.INHERIT, PolicyState.INHERIT,
                    PolicyState.INHERIT, PolicyState.INHERIT, null, null);
            assertThatThrownBy(() -> PolicyOverrideValidator.validate(row))
                    .isInstanceOfSatisfying(BusinessException.class, e ->
                            assertThat(e.getCode()).isEqualTo(CoreExceptionCode.FORBIDDEN.code()));
        }
    }

    /**
     * 通配路径合法用途放行：/** 开鉴权/限流（红线只拦"通配+免登录"组合）。
     */
    @Test
    void wildcardRootOtherDimensionsAllowed() {
        PolicyOverride row = new PolicyOverride("/**", "ALL",
                PolicyState.ENABLE, PolicyState.DISABLE, PolicyState.ENABLE,
                PolicyState.DISABLE, PolicyState.DISABLE, 100, 200);
        assertThatCode(() -> PolicyOverrideValidator.validate(row)).doesNotThrowAnyException();
    }

    /**
     * 精确路径 auth=DISABLE 合法（单接口匿名是策略存在的意义——红线只针对通配）。
     */
    @Test
    void exactPathAuthDisableAllowed() {
        PolicyOverride row = new PolicyOverride("/public/health", "ALL",
                PolicyState.DISABLE, PolicyState.INHERIT, PolicyState.INHERIT,
                PolicyState.INHERIT, PolicyState.INHERIT, null, null);
        assertThatCode(() -> PolicyOverrideValidator.validate(row)).doesNotThrowAnyException();
    }

    /**
     * 格式校验：空路径/无前导斜杠/非法方法 → INVALID；小写方法与 all 归一化放行。
     */
    @Test
    void formatViolationsRejected() {
        assertThatThrownBy(() -> PolicyOverrideValidator.validate(
                        new PolicyOverride(" ", "ALL", PolicyState.ENABLE, PolicyState.ENABLE,
                                PolicyState.ENABLE, PolicyState.ENABLE, PolicyState.ENABLE, null, null)))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getCode()).isEqualTo(CoreExceptionCode.INVALID_PARAM.code()));
        assertThatThrownBy(() -> PolicyOverrideValidator.validate(
                        new PolicyOverride("api/x", "ALL", PolicyState.ENABLE, PolicyState.ENABLE,
                                PolicyState.ENABLE, PolicyState.ENABLE, PolicyState.ENABLE, null, null)))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getCode()).isEqualTo(CoreExceptionCode.INVALID_PARAM.code()));
        assertThatThrownBy(() -> PolicyOverrideValidator.validate(
                        new PolicyOverride("/api/x", "FOO", PolicyState.ENABLE, PolicyState.ENABLE,
                                PolicyState.ENABLE, PolicyState.ENABLE, PolicyState.ENABLE, null, null)))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getCode()).isEqualTo(CoreExceptionCode.INVALID_PARAM.code()));
        assertThatCode(() -> PolicyOverrideValidator.validate(
                        new PolicyOverride("/api/x", "get", PolicyState.ENABLE, PolicyState.ENABLE,
                                PolicyState.ENABLE, PolicyState.ENABLE, PolicyState.ENABLE, null, null)))
                .doesNotThrowAnyException();
        assertThatCode(() -> PolicyOverrideValidator.validate(
                        new PolicyOverride("/api/x", "all", PolicyState.ENABLE, PolicyState.ENABLE,
                                PolicyState.ENABLE, PolicyState.ENABLE, PolicyState.ENABLE, null, null)))
                .doesNotThrowAnyException();
    }

    /**
     * 紧凑构造器归一化（完整评审 P2 修正钉死）：Store 实现方直接 new 传 null
     * 三态编码（DB 列 nullable 常态）→ 统一 INHERIT，解析层零 NPE 零静默失效。
     */
    @Test
    void canonicalConstructorNormalizesNullStates() {
        PolicyOverride row = new PolicyOverride("/api/x", "GET",
                null, null, null, null, null, null, null);
        assertThat(row.auth()).isEqualTo(PolicyState.INHERIT);
        assertThat(row.tenant()).isEqualTo(PolicyState.INHERIT);
        assertThat(row.rateLimit()).isEqualTo(PolicyState.INHERIT);
        assertThat(row.encrypt()).isEqualTo(PolicyState.INHERIT);
        assertThat(row.log()).isEqualTo(PolicyState.INHERIT);
        // null 编码行走解析全链不炸（此前 switch(null) NPE 会经 Filter fail-open 静默吞策略）
        assertThatCode(() -> resolver.resolve("/api/x", "GET", List.of(row)))
                .doesNotThrowAnyException();
        assertThat(resolver.resolve("/api/x", "GET", List.of(row)).auth())
                .as("null 编码归一 INHERIT 后走默认").isTrue();
    }

    /**
     * validate(null 行) 以业务码暴露而非 NPE（Store 返回集含 null 元素=实现缺陷）。
     */
    @Test
    void validateNullRowRejectedAsInvalid() {
        assertThatThrownBy(() -> PolicyOverrideValidator.validate(null))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getCode()).isEqualTo(CoreExceptionCode.INVALID_PARAM.code()));
    }

    // ==================== PolicyState 编码解析 ====================

    /**
     * fromCode：null/未知编码 fail-safe 回 INHERIT（DB 脏值免疫）。
     */
    @Test
    void fromCodeNullUnknownFallsToInherit() {
        assertThat(PolicyState.fromCode(null)).isEqualTo(PolicyState.INHERIT);
        assertThat(PolicyState.fromCode(99)).isEqualTo(PolicyState.INHERIT);
        assertThat(PolicyState.fromCode(0)).isEqualTo(PolicyState.INHERIT);
        assertThat(PolicyState.fromCode(1)).isEqualTo(PolicyState.ENABLE);
        assertThat(PolicyState.fromCode(2)).isEqualTo(PolicyState.DISABLE);
    }

    /**
     * PolicyOverride.of 宽松构造：null 编码统一 INHERIT（DB 行映射兼容）。
     */
    @Test
    void looseConstructorNormalizesNullCodes() {
        PolicyOverride row = PolicyOverride.of("/api/x", "GET", null, null, null, null, null, null, null);
        assertThat(row.auth()).isEqualTo(PolicyState.INHERIT);
        assertThat(row.tenant()).isEqualTo(PolicyState.INHERIT);
        assertThat(row.rateLimit()).isEqualTo(PolicyState.INHERIT);
        assertThat(row.encrypt()).isEqualTo(PolicyState.INHERIT);
        assertThat(row.log()).isEqualTo(PolicyState.INHERIT);
    }

    // ==================== RequestPolicyContext 契约 ====================

    /**
     * 上下文 set/get/clear + null 等价清除。
     */
    @Test
    void contextSetGetClearLifecycle() {
        ResolvedPolicy resolved = resolver.resolve("/api/x", "GET", List.of());
        assertThat(RequestPolicyContext.getPolicy()).isNull();
        RequestPolicyContext.setPolicy(resolved);
        assertThat(RequestPolicyContext.getPolicy()).isSameAs(resolved);
        RequestPolicyContext.clear();
        assertThat(RequestPolicyContext.getPolicy()).isNull();
        RequestPolicyContext.setPolicy(resolved);
        RequestPolicyContext.setPolicy(null);
        assertThat(RequestPolicyContext.getPolicy()).isNull();
    }

    // ==================== PolicyFilter 契约（Q3/Q7） ====================

    /**
     * Filter：contextPath 剥离归一化 → 解析 → 上下文填充 → 链后 finally 清（坑⑦免疫）。
     */
    @Test
    void filterNormalizesContextPathAndPopulatesThenClears() throws Exception {
        PolicySnapshot snapshot = snapshotWith(override("/api/anon", "ALL", 2, 0, 0, 0, 0));
        PolicyFilter filter = new PolicyFilter(resolver, snapshot);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/app/api/anon");
        request.setContextPath("/app");
        ResolvedPolicy[] captured = new ResolvedPolicy[1];
        filter.doFilter(request, new MockHttpServletResponse(), capturingChain(captured));
        assertThat(captured[0]).isNotNull();
        assertThat(captured[0].normalizedUri()).as("contextPath 已剥离——消费方零分叉").isEqualTo("/api/anon");
        assertThat(captured[0].auth()).isFalse();
        assertThat(RequestPolicyContext.getPolicy()).as("finally 必清——线程池复用防串策略").isNull();
    }

    /**
     * Filter：ROOT 部署（contextPath 空）原样匹配。
     */
    @Test
    void filterWithoutContextPathMatchesDirectly() throws Exception {
        PolicySnapshot snapshot = snapshotWith(override("/api/anon", "ALL", 2, 0, 0, 0, 0));
        PolicyFilter filter = new PolicyFilter(resolver, snapshot);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/anon");
        ResolvedPolicy[] captured = new ResolvedPolicy[1];
        filter.doFilter(request, new MockHttpServletResponse(), capturingChain(captured));
        assertThat(captured[0].normalizedUri()).isEqualTo("/api/anon");
    }

    /**
     * Filter：requestURI 恰为 contextPath（应用根请求 /app）→ 归一化为 "/"
     * （自评审 P2 修正——剥离后空串不得原样返回未剥离值）。
     */
    @Test
    void filterRootRequestNormalizesToSlash() throws Exception {
        PolicySnapshot snapshot = snapshotWith(override("/", "ALL", 2, 0, 0, 0, 0));
        PolicyFilter filter = new PolicyFilter(resolver, snapshot);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/app");
        request.setContextPath("/app");
        ResolvedPolicy[] captured = new ResolvedPolicy[1];
        filter.doFilter(request, new MockHttpServletResponse(), capturingChain(captured));
        assertThat(captured[0].normalizedUri()).as("应用根请求归一化为根路径").isEqualTo("/");
        assertThat(captured[0].auth()).as("根路径覆盖行生效").isFalse();
    }

    /**
     * Filter：解析异常 fail-open 降级——不拦流量、上下文保持 null（消费方走原语义）。
     */
    @Test
    void filterResolverFailureDegradesOpenWithoutContext() throws Exception {
        PolicyResolver throwing = new PolicyResolver(properties) {
            @Override
            public ResolvedPolicy resolve(String normalizedUri, String method, List<PolicyOverride> overrides) {
                throw new IllegalStateException("boom");
            }
        };
        PolicyFilter filter = new PolicyFilter(throwing, snapshotWith());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/x");
        ResolvedPolicy[] captured = new ResolvedPolicy[1];
        filter.doFilter(request, new MockHttpServletResponse(), capturingChain(captured));
        assertThat(captured[0]).as("降级态不填充上下文").isNull();
    }

    // ==================== 测试装置 ====================

    private PolicyOverride override(String path, @Nullable String method,
                                    int auth, int tenant, int rateLimit, int encrypt, int log) {
        return PolicyOverride.of(path, method, auth, tenant, rateLimit, encrypt, log, null, null);
    }

    private PolicySnapshot snapshotWith(PolicyOverride... rows) {
        return snapshotOf(List.of(rows));
    }

    private PolicySnapshot snapshotOf(List<PolicyOverride> rows) {
        PolicySnapshot snapshot = new PolicySnapshot(storeOf(rows), emptyProvider(), properties);
        snapshot.reloadStrict();
        return snapshot;
    }

    private PolicyStore storeOf(List<PolicyOverride> rows) {
        return () -> rows;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> emptyProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private FilterChain capturingChain(ResolvedPolicy[] captured) {
        return new FilterChain() {
            @Override
            public void doFilter(ServletRequest request, ServletResponse response) {
                captured[0] = RequestPolicyContext.getPolicy();
            }
        };
    }
}
