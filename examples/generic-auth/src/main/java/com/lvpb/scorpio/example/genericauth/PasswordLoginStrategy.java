package com.lvpb.scorpio.example.genericauth;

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
 * 示例密码登录策略（业务侧实现，L1 不内置）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class PasswordLoginStrategy implements LoginStrategy {

    /** 用户 SPI */
    private final AuthProvider authProvider;

    /**
     * @param authProvider 用户 SPI
     */
    public PasswordLoginStrategy(AuthProvider authProvider) {
        this.authProvider = authProvider;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public @NonNull String getGrantType() {
        return "password";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public @NonNull AuthUser authenticate(@NonNull LoginCommand command) {
        AuthUser user = authProvider.findByUsername(command.username());
        if (user == null || !PasswordHasher.verify(command.password(), user.password())) {
            throw new BusinessException(CoreExceptionCode.UNAUTHORIZED, "用户名或密码错误");
        }
        return user;
    }
}
