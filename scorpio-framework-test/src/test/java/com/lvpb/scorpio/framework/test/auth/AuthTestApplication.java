package com.lvpb.scorpio.framework.test.auth;

import com.lvpb.scorpio.framework.auth.strategy.PasswordHasher;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import java.util.Set;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * auth 模块测试最小应用（Mock AuthProvider 在场——红线 Bean 校验通过）。
 *
 * <p>exclude 排除 datasource/tenant 装配（互染隔离——F2 范式沿用）。</p>
 */
@SpringBootConfiguration
@EnableAutoConfiguration
public class AuthTestApplication {

    /**
     * Mock AuthProvider（测试专用——红线 Bean 最小实现）。
     *
     * @return Mock SPI
     */
    @Bean
    public AuthProvider mockAuthProvider() {
        return new AuthProvider() {
            @Override
            public AuthUser findByUsername(String username) {
                if ("admin".equals(username)) {
                    return AuthUser.of(1L, "admin", PasswordHasher.hash("admin123"));
                }
                return null;
            }

            @Override
            public Set<String> findPermissions(Long userId) {
                return Set.of("user:read", "user:write", "admin:panel");
            }

            @Override
            public Set<String> findRoles(Long userId) {
                return Set.of("admin");
            }

            @Override
            public AuthUser findUserBySocial(String platform, String openId) {
                return null;
            }
        };
    }
}
