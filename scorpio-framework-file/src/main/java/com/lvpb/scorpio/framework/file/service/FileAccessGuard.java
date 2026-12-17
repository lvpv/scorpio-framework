package com.lvpb.scorpio.framework.file.service;

import com.lvpb.scorpio.framework.core.context.UserInfo;
import com.lvpb.scorpio.framework.core.exception.FrameworkException;
import com.lvpb.scorpio.framework.file.exception.FileReason;
import com.lvpb.scorpio.framework.file.spi.FileAccessContext;
import com.lvpb.scorpio.framework.file.spi.FileAudience;
import com.lvpb.scorpio.framework.file.store.FileGrant;
import com.lvpb.scorpio.framework.file.store.FileGrantStore;
import com.lvpb.scorpio.framework.file.store.FileMetadata;
import java.util.Objects;

/**
 * 受众执法（无 simple 跳过）。附着文件在未委托时同样按受众。
 *
 * @author lvpb
 * @since 2026-12-13
 */
final class FileAccessGuard {

    private FileAccessGuard() {
    }

    static void assertReadable(FileMetadata metadata, FileAccessContext context, FileGrantStore grants) {
        if (isAdmin(context)) {
            return;
        }
        switch (Objects.isNull(metadata.audience()) ? FileAudience.PRIVATE : metadata.audience()) {
            case PUBLIC -> {
                // 匿名可读
            }
            case TENANT -> {
                if (Objects.isNull(context.userId()) || !Objects.equals(context.tenantId(), metadata.tenantId())) {
                    throw denied();
                }
            }
            case PRIVATE -> {
                boolean self = Objects.nonNull(context.userId()) && context.userId().equals(metadata.uploaderId());
                if (!self && !hasGrant(metadata, context, grants, FileGrant.ACTION_READ)) {
                    throw denied();
                }
            }
        }
    }

    /**
     * 写/删只允许上传者、管理员、Grant DELETE。
     */
    static void assertWritable(FileMetadata metadata, FileAccessContext context, FileGrantStore grants) {
        if (isAdmin(context)) {
            return;
        }
        boolean self = Objects.nonNull(context.userId()) && context.userId().equals(metadata.uploaderId());
        if (self || hasGrant(metadata, context, grants, FileGrant.ACTION_DELETE)) {
            return;
        }
        throw denied();
    }

    static boolean isAdmin(FileAccessContext context) {
        if (context.admin()) {
            return true;
        }
        for (String code : context.permissions()) {
            if ("file:admin".equals(code) || "*".equals(code) || UserInfo.PERMISSION_ALL.equals(code)) {
                return true;
            }
        }
        return false;
    }

    /**
     * USER、ROLE（角色标识或角色 ID）、DEPT（组织 ID）、PERMISSION。
     */
    private static boolean hasGrant(FileMetadata metadata, FileAccessContext context,
                                    FileGrantStore grants, String action) {
        if (Objects.isNull(grants)) {
            return false;
        }
        Long tenantId = metadata.tenantId();
        String fileId = metadata.fileId();
        if (Objects.nonNull(context.userId()) && grants.hasAction(
                tenantId, fileId, FileGrant.SUBJECT_USER, String.valueOf(context.userId()), action)) {
            return true;
        }
        for (String role : context.roleKeys()) {
            if (grants.hasAction(tenantId, fileId, FileGrant.SUBJECT_ROLE, role, action)) {
                return true;
            }
        }
        for (String roleId : context.roleIds()) {
            if (grants.hasAction(tenantId, fileId, FileGrant.SUBJECT_ROLE, roleId, action)) {
                return true;
            }
        }
        for (Long orgId : context.orgIds()) {
            if (grants.hasAction(tenantId, fileId, FileGrant.SUBJECT_DEPT, String.valueOf(orgId), action)) {
                return true;
            }
        }
        for (String code : context.permissions()) {
            if (grants.hasAction(tenantId, fileId, FileGrant.SUBJECT_PERMISSION, code, action)) {
                return true;
            }
        }
        return false;
    }

    private static FrameworkException denied() {
        return new FrameworkException(FileReason.FILE_ACCESS_DENIED);
    }
}
