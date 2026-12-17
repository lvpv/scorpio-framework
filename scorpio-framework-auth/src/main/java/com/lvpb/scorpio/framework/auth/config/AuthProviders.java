package com.lvpb.scorpio.framework.auth.config;

import com.lvpb.scorpio.framework.auth.exception.AuthReason;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;

/**
 * {@link AuthProvider} 唯一性校验。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public final class AuthProviders {

    private AuthProviders() {
    }

    /**
     * @return 唯一 AuthProvider
     * @throws FrameworkException 0 个或 &gt;1 个
     *
     * @param provider 提供方
     */
    public static AuthProvider requireUnique(ObjectProvider<AuthProvider> provider) {
        AuthProvider unique = provider.getIfUnique();
        if (Objects.nonNull(unique)) {
            return unique;
        }
        long count = provider.stream().count();
        if (count == 0) {
            throw new FrameworkException(AuthReason.AUTH_PROVIDER_REQUIRED);
        }
        throw new FrameworkException(AuthReason.AUTH_PROVIDER_DUPLICATE);
    }
}
