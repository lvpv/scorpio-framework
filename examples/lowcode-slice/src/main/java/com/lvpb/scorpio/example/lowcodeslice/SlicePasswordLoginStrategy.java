package com.lvpb.scorpio.example.lowcodeslice;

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
 * 切片密码登录策略（业务 SPI；L1 auth 不内置具体策略）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Component
public class SlicePasswordLoginStrategy implements LoginStrategy {

    /** 用户 SPI */
    private final AuthProvider authProvider;

    /**
     * @param authProvider 用户 SPI
     */
    public SlicePasswordLoginStrategy(AuthProvider authProvider) {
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
