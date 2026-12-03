package com.lvpb.scorpio.example.genericauth;

import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.auth.strategy.PasswordHasher;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 示例 AuthProvider（内存用户，不落库）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class DemoAuthProvider implements AuthProvider {

    /**
     * {@inheritDoc}
     */
    @Override
    public @Nullable AuthUser findByUsername(String username) {
        if ("admin".equals(username)) {
            return AuthUser.of(1L, "admin", PasswordHasher.hash("admin123"));
        }
        return null;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Set<String> findPermissions(Long userId) {
        return Set.of("demo:read");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Set<String> findRoles(Long userId) {
        return Set.of("admin");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public @Nullable AuthUser findUserBySocial(String platform, String openId) {
        return null;
    }
}
