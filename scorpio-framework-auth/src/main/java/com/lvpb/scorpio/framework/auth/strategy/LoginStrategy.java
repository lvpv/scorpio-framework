package com.lvpb.scorpio.framework.auth.strategy;

import com.lvpb.scorpio.framework.auth.spi.user.AuthUser;
import org.jspecify.annotations.NonNull;
import com.lvpb.scorpio.framework.auth.facade.LoginCommand;

/**
 * 登录策略 SPI（17 号规格 Q-A04③——NATIVE 多方式策略注册表）
 *
 * <p>与 OAUTH2 的 grant handler 同构策略模式：业务实现一个接口
 * 两处可用（NATIVE 门面分发 / OAUTH2 grant 分发）。password 必有
 * + sms_code/social 可选——业务注册 Bean 即扩展登录方式。</p>
 *
 * @author lvpb
 */
public interface LoginStrategy {

    /**
     * 策略支持的登录方式标识。
     *
     * @return grantType（如 "password" / "sms_code" / "social"）
     */
    @NonNull
    String getGrantType();

    /**
     * 执行认证（v1.2：返回用户对象——门面需要用户信息做 enhancer 回调与审计，
     * 只回 userId 会丢弃策略期已查得的用户信息）。
     *
     * @param command 登录命令（username/password/phone/code/platform/socialUserId 等）
     * @return 认证出的用户（内部再由门面构造复合 loginId 与预载）
     */
    @NonNull
    AuthUser authenticate(@NonNull LoginCommand command);
}
