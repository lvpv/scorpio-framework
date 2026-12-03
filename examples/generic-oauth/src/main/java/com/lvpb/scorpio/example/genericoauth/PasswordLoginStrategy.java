package com.lvpb.scorpio.example.genericoauth;

import com.lvpb.scorpio.framework.auth.facade.LoginCommand;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import com.lvpb.scorpio.framework.auth.strategy.LoginStrategy;
import com.lvpb.scorpio.framework.auth.strategy.PasswordHasher;
import com.lvpb.scorpio.framework.core.exception.BusinessException;
import com.lvpb.scorpio.framework.core.exception.CoreExceptionCode;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;

/**
 * 密码登录策略（auth 引擎必需）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class PasswordLoginStrategy implements LoginStrategy {

    private final AuthProvider authProvider;

    public PasswordLoginStrategy(AuthProvider authProvider) {
        this.authProvider = authProvider;
    }

    @Override
    public @NonNull String getGrantType() {
        return "password";
    }

    @Override
    public @NonNull AuthUser authenticate(@NonNull LoginCommand command) {
        AuthUser user = authProvider.findByUsername(command.username());
        if (user == null || !PasswordHasher.verify(command.password(), user.password())) {
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "用户名或密码错误");
        }
        return user;
    }
}
