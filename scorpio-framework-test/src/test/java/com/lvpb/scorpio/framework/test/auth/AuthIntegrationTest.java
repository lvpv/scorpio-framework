package com.lvpb.scorpio.framework.test.auth;

import com.lvpb.scorpio.framework.auth.strategy.PasswordHasher;
import com.lvpb.scorpio.framework.auth.resolver.UnifiedTokenResolver;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * auth 模块 Spring 装配集成测试（17 号规格批次 5）
 *
 * <p>验证装配链路：AuthProvider 注入（红线 Bean 在场）→ 权限桥 →
 * LoginStrategy SPI（全归业务）→ UnifiedTokenResolver（原生分支）。
 * StpUtil 会话操作需 Web 上下文——归 web 模块 MockMvc 或后续批次。</p>
 *
 * @author lvpb
 */
@SpringBootTest(classes = AuthTestApplication.class, properties = {
        "spring.autoconfigure.exclude=com.baomidou.dynamic.datasource.spring.boot.autoconfigure.DynamicDataSourceAutoConfiguration,org.redisson.spring.starter.RedissonAutoConfigurationV4",
        "scorpio.datasource.enabled=false",
        "scorpio.tenant.enabled=false",
        "scorpio.file.enabled=false",
        "scorpio.excel.enabled=false",
        "scorpio.job.enabled=false",
        "scorpio.auth.permission-source=provider"
})
class AuthIntegrationTest {

    @Autowired
    private AuthProvider authProvider;

    @Autowired
    private UnifiedTokenResolver nativeTokenResolver;

    /**
     * AuthProvider 注入（红线 Bean 在场——必需 SPI 校验通过）。
     */
    @Test
    void providerInjected() {
        assertThat(authProvider).isNotNull();
        AuthUser user = authProvider.findByUsername("admin");
        assertThat(user).isNotNull();
        assertThat(user.userId()).isEqualTo(1L);
        assertThat(PasswordHasher.verify("admin123", user.password())).isTrue();
    }

    /**
     * UnifiedTokenResolver 原生分支注入（bean 收集含 auth 内置分支）。
     */
    @Test
    void nativeTokenResolverInjected() {
        assertThat(nativeTokenResolver).isNotNull();
        assertThat(nativeTokenResolver).isInstanceOf(
                com.lvpb.scorpio.framework.auth.resolver.NativeTokenResolver.class);
    }

    /**
     * 权限桥可构造（依赖 AuthProvider + 配置面注入完整）。
     */
    @Test
    void permissionSourceConfigured() {
        Set<String> permissions = authProvider.findPermissions(1L);
        assertThat(permissions).contains("user:read", "user:write");
        Set<String> roles = authProvider.findRoles(1L);
        assertThat(roles).contains("admin");
    }
}
