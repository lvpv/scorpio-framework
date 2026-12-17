package com.lvpb.scorpio.framework.file.store;

import com.lvpb.scorpio.framework.file.spi.FileAccessContext;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Grant 台账 SPI（最小：写入 + 按当前主体判一个动作）。
 *
 * @author lvpb
 * @since 2026-12-13
 */
public interface FileGrantStore {

    /**
     * 新增授权。
     *
     * @param grant 行
     * @return 落库后
     */
    FileGrant insert(FileGrant grant);

    /**
     * 精确主体是否持有未过期动作。
     *
     * @param tenantId    租户
     * @param fileId      文件
     * @param subjectType USER / ROLE / DEPT / PERMISSION
     * @param subjectId   主体
     * @param action      READ / DELETE / PRESIGN
     * @return true 命中
     */
    boolean hasAction(Long tenantId, String fileId, String subjectType, String subjectId, String action);

    /**
     * 某文件未过期的授权行。
     *
     * @param tenantId 租户
     * @param fileId   文件 ID
     * @return 授权
     */
    List<FileGrant> listByFileId(Long tenantId, String fileId);

    /**
     * 当前主体是否持有未过期动作。
     *
     * @param tenantId 租户
     * @param fileId   文件
     * @param action   READ / DELETE / PRESIGN
     * @param context  请求侧
     * @param now      当前时刻
     * @return true 放行
     */
    boolean allows(Long tenantId, String fileId, String action, FileAccessContext context, LocalDateTime now);
}
