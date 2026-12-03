package com.lvpb.scorpio.framework.auth.bridge;

import cn.dev33.satoken.model.wrapperInfo.SaDisableWrapperInfo;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.stp.StpInterface;
import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.core.util.ObjectUtil;
import com.lvpb.scorpio.framework.auth.config.ScorpioAuthProperties;
import com.lvpb.scorpio.framework.auth.session.CompositeLoginId;
import com.lvpb.scorpio.framework.auth.spi.user.AuthProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

/**
 * 权限桥（17 号 Q-A03②——六桥之 StpInterface）。
 *
 * <p>{@link StpInterface} → {@link AuthProvider}：注解鉴权数据源；业务零 Sa-Token 感知。</p>
 *
 * <p>权限双档（Q-A04②）：session 档读登录预载的 SaSession；provider 档每次查 SPI。
 * 封禁联动：{@link #isDisabled} 经 SPI {@code findDisableRemainSeconds} 持久化兜底。</p>
 *
 * @author lvpb
 * @since 2026-12-03
 */
@RequiredArgsConstructor
public class PermissionBridge implements StpInterface {

    /** SaSession 权限聚合键（登录门面写入——账号级共享） */
    public static final String SESSION_PERMISSION_KEY = "scorpio:permissions";

    /** SaSession 角色聚合键 */
    public static final String SESSION_ROLE_KEY = "scorpio:roles";

    /** 业务 SPI */
    private final AuthProvider authProvider;
    /** 模块配置面 */
    private final ScorpioAuthProperties properties;

    /**
     * @param loginId   复合 loginId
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
     * @param loginId   复合 loginId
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
     * 账号封禁持久化兜底（官方 StpInterface.isDisabled——缓存丢失时查库）。
     *
     * @param loginId   复合 loginId
     * @param service   业务标识
     * @param loginType 账号类型
     * @return 封禁包装
     */
    @Override
    public SaDisableWrapperInfo isDisabled(Object loginId, String service, String loginType) {
        Long userId = CompositeLoginId.parseUserIdSafely(String.valueOf(loginId));
        if (ObjectUtil.isNull(userId)) {
            return SaDisableWrapperInfo.createNotDisabled();
        }
        Long remainSeconds = authProvider.findDisableRemainSeconds(userId, service);
        if (ObjectUtil.isNull(remainSeconds)) {
            return SaDisableWrapperInfo.createNotDisabled();
        }
        // level 最小 1；剩余秒 -1=永久
        return SaDisableWrapperInfo.createDisabled(remainSeconds, 1);
    }

    /**
     * @param loginId 复合 loginId
     * @param key     Session 键
     * @return 权限集；null 表示走 provider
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
