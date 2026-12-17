package com.lvpb.scorpio.framework.auth.satoken;

import cn.dev33.satoken.model.wrapperInfo.SaDisableWrapperInfo;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.session.LoginIds;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * 官方 {@link StpInterface}：权限 / 角色 / 封禁 → {@link AuthProvider}。
 *
 * <p>{@code permissionSource=session} 时：先读 Account-Session 缓存；未命中则回源并回写，
 * 避免鉴权热路径反复打 Provider。</p>
 *
 * @author lvpb
 * @since 2026-12-04
 */
@RequiredArgsConstructor
public class StpInterfaceImpl implements StpInterface {

    /** 固定取值 {@code scorpio:permissions}。 */
    public static final String SESSION_PERMISSION_KEY = "scorpio:permissions";
    /** 固定取值 {@code scorpio:roles}。 */
    public static final String SESSION_ROLE_KEY = "scorpio:roles";

    private final @NonNull AuthProvider authProvider;
    private final @NonNull ScorpioAuthProperties properties;

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginId 登录标识
     * @param loginType 登录类型
     * @return 结果集合
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Set<String> cached = readCached(loginId, SESSION_PERMISSION_KEY);
        if (Objects.nonNull(cached)) {
            return new ArrayList<>(cached);
        }
        Long userId = LoginIds.parseUserId(loginId);
        if (Objects.isNull(userId)) {
            return new ArrayList<>();
        }
        List<String> permissions = new ArrayList<>(authProvider.findPermissions(userId));
        writeCached(loginId, SESSION_PERMISSION_KEY, new HashSet<>(permissions));
        return permissions;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @param loginId 登录标识
     * @param loginType 登录类型
     * @return 结果集合
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Set<String> cached = readCached(loginId, SESSION_ROLE_KEY);
        if (Objects.nonNull(cached)) {
            return new ArrayList<>(cached);
        }
        Long userId = LoginIds.parseUserId(loginId);
        if (Objects.isNull(userId)) {
            return new ArrayList<>();
        }
        List<String> roles = new ArrayList<>(authProvider.findRoles(userId));
        writeCached(loginId, SESSION_ROLE_KEY, new HashSet<>(roles));
        return roles;
    }

    /**
     * 是否已禁用。
     *
     * {@inheritDoc}
     *
     * @param loginId 登录标识
     * @param service 服务
     * @param loginType 登录类型
     * @return 结果
     */
    @Override
    public SaDisableWrapperInfo isDisabled(Object loginId, String service, String loginType) {
        Long userId = LoginIds.parseUserId(loginId);
        if (Objects.isNull(userId)) {
            return SaDisableWrapperInfo.createNotDisabled();
        }
        Long remain = authProvider.findDisableRemainSeconds(userId, service);
        if (Objects.isNull(remain)) {
            return SaDisableWrapperInfo.createNotDisabled();
        }
        return SaDisableWrapperInfo.createDisabled(remain, 1);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    private Set<String> readCached(Object loginId, String key) {
        if (properties.getPermissionSource() != ScorpioAuthProperties.PermissionSource.session) {
            return null;
        }
        SaSession session = StpUtil.getSessionByLoginId(loginId, false);
        if (Objects.isNull(session)) {
            return null;
        }
        Object cached = session.get(key);
        return Objects.nonNull(cached) ? (Set<String>) cached : null;
    }

    private void writeCached(Object loginId, String key, Set<String> value) {
        if (properties.getPermissionSource() != ScorpioAuthProperties.PermissionSource.session) {
            return;
        }
        SaSession session = StpUtil.getSessionByLoginId(loginId, false);
        if (Objects.isNull(session)) {
            return;
        }
        session.set(key, value);
    }
}
