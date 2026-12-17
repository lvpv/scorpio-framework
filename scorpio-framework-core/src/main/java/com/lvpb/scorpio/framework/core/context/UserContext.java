package com.lvpb.scorpio.framework.core.context;

import com.lvpb.scorpio.framework.core.annotation.FrameworkInternal;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * 用户上下文（ThreadLocal 薄槽：仅 set/get/clear + 字段便捷读）。
 *
 * <p>鉴权判定不在本类。写入由 auth、job、mq、{@link ContextSnapshot} 等框架路径负责。
 * ThreadLocal 读写是每请求热路径，判空保留 {@code == null}，避免包装调用。</p>
 *
 * @author lvpb
 * @since 2026-11-27
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class UserContext {

    /** 当前线程用户快照 */
    private static final ThreadLocal<UserInfo> USER_HOLDER = new ThreadLocal<>();

    /**
     * 当前用户快照；未写入时 null。
     *
     * @return 用户快照或 null
     */
    public static @Nullable UserInfo getUser() {
        return USER_HOLDER.get();
    }

    /**
     * 当前用户 ID；未登录/未写入时 null。
     *
     * @return 用户 ID 或 null
     */
    public static @Nullable Long getUserId() {
        UserInfo user = getUser();
        return user == null ? null : user.getUserId();
    }

    /**
     * 当前登录名；未写入时 null。
     *
     * @return username 或 null
     */
    public static @Nullable String getUsername() {
        UserInfo user = getUser();
        return user == null ? null : user.getUsername();
    }

    /**
     * 当前租户 ID；未写入时 null。
     *
     * @return 租户 ID 或 null
     */
    public static @Nullable Long getTenantId() {
        UserInfo user = getUser();
        return user == null ? null : user.getTenantId();
    }

    /**
     * 当前角色 ID 集合；未写入时 null。
     *
     * @return roleIds 或 null
     */
    public static @Nullable Set<Long> getRoleIds() {
        UserInfo user = getUser();
        return user == null ? null : user.getRoleIds();
    }

    /**
     * 当前角色标识集合；未写入时 null。
     *
     * @return roleKeys 或 null
     */
    public static @Nullable Set<String> getRoleKeys() {
        UserInfo user = getUser();
        return user == null ? null : user.getRoleKeys();
    }

    /**
     * 当前权限标识集合；未写入时 null。
     *
     * @return permissions 或 null
     */
    public static @Nullable Set<String> getPermissions() {
        UserInfo user = getUser();
        return user == null ? null : user.getPermissions();
    }

    /**
     * 当前组织 ID 集合；未写入时 null。
     *
     * @return orgIds 或 null
     */
    public static @Nullable Set<Long> getOrgIds() {
        UserInfo user = getUser();
        return user == null ? null : user.getOrgIds();
    }

    /**
     * 主组织 ID；未写入时 null。
     *
     * @return mainOrgId 或 null
     */
    public static @Nullable Long getMainOrgId() {
        UserInfo user = getUser();
        return user == null ? null : user.getMainOrgId();
    }

    /**
     * 当前生效组织 ID；未写入时 null。
     *
     * @return activeOrgId 或 null
     */
    public static @Nullable Long getActiveOrgId() {
        UserInfo user = getUser();
        return user == null ? null : user.getActiveOrgId();
    }

    /**
     * 写入用户快照。
     *
     * @param userInfo 用户快照；null 等同清除
     */
    @FrameworkInternal("仅 auth/job/mq 等框架模块与 core 桥接调用，业务代码禁止写入")
    public static void set(@Nullable UserInfo userInfo) {
        doWrite(userInfo);
    }

    /**
     * 清除用户快照。
     */
    @FrameworkInternal("仅 auth/job/mq 等框架模块与 core 桥接调用，业务代码禁止清除")
    public static void clear() {
        doClear();
    }

    /**
     * 写入快照（包私有，供 ContextScope 恢复）。
     *
     * @param userInfo 用户快照
     */
    static void doWrite(UserInfo userInfo) {
        if (userInfo == null) {
            doClear();
            return;
        }
        USER_HOLDER.set(userInfo);
    }

    /**
     * 清除快照（包私有）。
     */
    static void doClear() {
        USER_HOLDER.remove();
    }
}
