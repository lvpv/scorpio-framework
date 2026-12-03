package com.lvpb.scorpio.example.genericoauth;

import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.auth.strategy.PasswordHasher;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 内存用户（oauth 依赖 auth 引擎）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class DemoAuthProvider implements AuthProvider {

    @Override
    public @Nullable AuthUser findByUsername(String username) {
        if ("admin".equals(username)) {
            return AuthUser.of(1L, "admin", PasswordHasher.hash("admin123"));
        }
        return null;
    }

    @Override
    public Set<String> findPermissions(Long userId) {
        return Set.of("demo:read");
    }

    @Override
    public Set<String> findRoles(Long userId) {
        return Set.of("admin");
    }

    @Override
    public @Nullable AuthUser findUserBySocial(String platform, String openId) {
        return null;
    }
}
