package com.lvpb.scorpio.framework.file.store;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 库文件授权（契约 23——最小 Grant；低代码行级权限不进此表）。
 *
 * @param id          主键
 * @param tenantId    租户
 * @param fileId      文件 ID
 * @param subjectType USER / ROLE / DEPT / PERMISSION
 * @param subjectId   主体 ID（用户数字、角色标识或 ID、部门 ID、权限码）
 * @param action      READ / DELETE / PRESIGN
 * @param expiresAt   过期；空=不过期
 * @author lvpb
 * @since 2026-12-13
 */
public record FileGrant(
        Long id,
        Long tenantId,
        String fileId,
        String subjectType,
        String subjectId,
        String action,
        @Nullable LocalDateTime expiresAt) {

    public static final String SUBJECT_USER = "USER";
    /**
     * 主体角色。
     */
    public static final String SUBJECT_ROLE = "ROLE";
    /**
     * 主体DEPT。
     */
    public static final String SUBJECT_DEPT = "DEPT";
    /**
     * 主体权限。
     */
    public static final String SUBJECT_PERMISSION = "PERMISSION";

    /**
     * 动作READ。
     */
    public static final String ACTION_READ = "READ";
    /**
     * 动作删除。
     */
    public static final String ACTION_DELETE = "DELETE";
    /**
     * 动作PRESIGN。
     */
    public static final String ACTION_PRESIGN = "PRESIGN";
}
