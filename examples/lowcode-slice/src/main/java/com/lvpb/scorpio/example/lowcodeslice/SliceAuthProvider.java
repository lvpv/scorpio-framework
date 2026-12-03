package com.lvpb.scorpio.example.lowcodeslice;

import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.auth.strategy.PasswordHasher;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * 切片内存 AuthProvider（用户表在 L2，此处仅证明平台登录编排用法）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class SliceAuthProvider implements AuthProvider {

    /**
     * {@inheritDoc}
     */
    @Override
    public @Nullable AuthUser findByUsername(String username) {
        if ("platform".equals(username)) {
            return AuthUser.of(100L, "platform", PasswordHasher.hash("platform123"));
        }
        return null;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Set<String> findPermissions(Long userId) {
        return Set.of("platform:read");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Set<String> findRoles(Long userId) {
        return Set.of("platform");
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public @Nullable AuthUser findUserBySocial(String platform, String openId) {
        return null;
    }
}
