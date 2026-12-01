package com.lvpb.scorpio.framework.auth.bridge;

import cn.hutool.core.util.ObjectUtil;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.spi.AuthProvider;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;

/**
 * 权限桥（17 号规格 Q-A03②——六桥之一）
 *
 * <p>StpInterface 是 Sa-Token 注解鉴权的数据源接口——本桥把 Sa-Token 的
 * 复合 loginId parse 后调 AuthProvider。业务零 Sa-Token 感知。</p>
 *
 * <p>权限双档（Q-A04②）：session 档（默认）登录时预载 SaSession
 * ——桥直读 Session 零查库；provider 档每次查 AuthProvider。</p>
 *
 * @author lvpb
 */
public class ScorpioStpInterface implements StpInterface {

    /**
     * SaSession 权限聚合键（登录门面写入——账号级共享）
     */
    public static final String SESSION_PERMISSION_KEY = "scorpio:permissions";
    public static final String SESSION_ROLE_KEY = "scorpio:roles";

    private final AuthProvider authProvider;
    private final ScorpioAuthProperties properties;

    /**
     * 构造注入。
     *
     * @param authProvider 业务 SPI
     * @param properties   模块配置面
     */
    public ScorpioStpInterface(AuthProvider authProvider, ScorpioAuthProperties properties) {
        this.authProvider = authProvider;
        this.properties = properties;
    }

    /**
     * 权限码查询（@SaCheckPermission 数据源）。
     *
     * @param loginId  复合 loginId
     * @param loginType 账号类型
     * @return 权限码集合
     */
    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        Set<String> cached = readCached(String.valueOf(loginId), SESSION_PERMISSION_KEY);
        if (ObjectUtil.isNotNull(cached)) {
            return new ArrayList<>(cached);
        }
        Long userId = CompositeLoginId.parseUserIdSafely(String.valueOf(loginId));
        if (ObjectUtil.isNull(userId)) {
            return new ArrayList<>();
        }
        return new ArrayList<>(authProvider.findPermissions(userId));
    }

    /**
     * 角色码查询（@SaCheckRole 数据源）。
     *
     * @param loginId  复合 loginId
     * @param loginType 账号类型
     * @return 角色码集合
     */
    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        Set<String> cached = readCached(String.valueOf(loginId), SESSION_ROLE_KEY);
        if (ObjectUtil.isNotNull(cached)) {
            return new ArrayList<>(cached);
        }
        Long userId = CompositeLoginId.parseUserIdSafely(String.valueOf(loginId));
        if (ObjectUtil.isNull(userId)) {
            return new ArrayList<>();
        }
        return new ArrayList<>(authProvider.findRoles(userId));
    }

    /**
     * 从 SaSession 读预载权限（session 档模式——登录门面写入）。
     *
     * @param loginId 复合 loginId
     * @param key     Session 键
     * @return 权限集；null 表示走 provider 查询
     */
    @SuppressWarnings("unchecked")
    @Nullable
    private Set<String> readCached(String loginId, String key) {
        if (properties.getPermissionSource() != ScorpioAuthProperties.PermissionSource.session) {
            return null;
        }
        SaSession session = StpUtil.getSessionByLoginId(loginId);
        if (ObjectUtil.isNull(session)) {
            return null;
        }
        Object cached = session.get(key);
        return ObjectUtil.isNotNull(cached) ? (Set<String>) cached : null;
    }
}
