package com.lvpb.scorpio.framework.auth.spi.user;

import java.util.Set;
import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 会话鉴权数据回源 SPI（权限 / 角色 / 封禁 / 可选用户快照）。
 *
 * <p><b>不是</b>登录方式编排：验密由业务决定（普通登录 / oauth），完成后再调
 * {@link com.lvpb.scorpio.framework.auth.session.AuthSession#login}。
 * 本接口供 {@code StpInterface}、Session 预载与 Listener 审计使用。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
public interface AuthProvider {

    /**
     * 按用户 ID 取快照（身份 Filter / 审计可选）；默认 null。
     */
    default @Nullable AuthUser findByUserId(@NonNull Long userId) {
        return null;
    }

    /**
     * 权限码集合（{@code @SaCheckPermission}）。
     */
    @NonNull
    Set<String> findPermissions(@NonNull Long userId);

    /**
     * 角色标识集合（{@code @SaCheckRole}）。
     */
    @NonNull
    Set<String> findRoles(@NonNull Long userId);

    /**
     * 登录成功审计钩子（由 {@code SaTokenListener} 回调）。
     */
    default void onLoginSuccess(
            @NonNull Long userId, @NonNull String grantType, @NonNull String ip, @NonNull String userAgent) {
    }

    /**
     * 封禁剩余秒（{@code StpInterface#isDisabled} 持久化兜底）。
     *
     * @return null=未封禁；-1=永久；&gt;0=剩余秒
     */
    default @Nullable Long findDisableRemainSeconds(@NonNull Long userId, @Nullable String service) {
        AuthUser user = findByUserId(userId);
        if (ObjectUtil.isNull(user)) {
            return null;
        }
        return user.isDisabled() ? -1L : null;
    }
}
