package com.lvpb.scorpio.framework.file.spi;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;

/**
 * 文件访问上下文，描述当前请求。
 *
 * <p>管理员 = 权限码 {@code file:admin} 或 {@code *}，不是死布尔。</p>
 *
 * @param tenantId    当前租户（无租户则拒绝受保护操作）
 * @param userId      当前用户（匿名为 null）
 * @param fileAdmin   是否持有 file:admin / *
 * @param requestId   请求标识
 * @param roleKeys    角色标识
 * @param roleIds     角色 ID 的字符串形式（Grant ROLE 可写数字或标识）
 * @param orgIds      组织 / 部门 ID
 * @param permissions 权限码
 * @author lvpb
 * @since 2026-12-02
 */
public record FileAccessContext(
        @Nullable Long tenantId,
        @Nullable Long userId,
        boolean fileAdmin,
        @Nullable String requestId,
        Set<String> roleKeys,
        Set<String> roleIds,
        Set<Long> orgIds,
        Set<String> permissions) {

    public FileAccessContext {
        roleKeys = Objects.isNull(roleKeys) ? Set.of() : Set.copyOf(roleKeys);
        roleIds = Objects.isNull(roleIds) ? Set.of() : Set.copyOf(roleIds);
        orgIds = Objects.isNull(orgIds) ? Set.of() : Set.copyOf(orgIds);
        permissions = Objects.isNull(permissions) ? Set.of() : Set.copyOf(permissions);
    }

    /**
     * 仅租户与用户（无 Grant 主体）。
     */
    public static FileAccessContext of(@Nullable Long tenantId, @Nullable Long userId, boolean fileAdmin) {
        return new FileAccessContext(tenantId, userId, fileAdmin, null, Set.of(), Set.of(), Set.of(), Set.of());
    }

    /**
     * 兼容五参构造（权限码列表；角色与部门为空）。
     *
     * @param tenantId    租户
     * @param userId      用户
     * @param admin       是否 file:admin
     * @param requestId   请求标识
     * @param permissions 权限码
     */
    public FileAccessContext(@Nullable Long tenantId, @Nullable Long userId, boolean admin,
                             @Nullable String requestId, @Nullable Collection<String> permissions) {
        this(tenantId, userId, admin, requestId, Set.of(), Set.of(), Set.of(),
                Objects.isNull(permissions) ? Set.of() : Set.copyOf(permissions));
    }

    /**
     * 管理员位（权限码 {@code file:admin} / {@code *}）。
     *
     * @return true 放行横切
     */
    public boolean admin() {
        return fileAdmin;
    }
}
