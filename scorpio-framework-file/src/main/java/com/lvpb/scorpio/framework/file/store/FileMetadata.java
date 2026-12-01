package com.lvpb.scorpio.framework.file.store;

import com.lvpb.scorpio.framework.file.spi.FileVisibility;
import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 文件元数据（31 号 Q1/Q4-Ext/Q5-Ext——Store SPI 行契约，框架写框架读的台账）。
 *
 * <p><b>owner 与 business 双轨正交</b>：business=挂哪个业务记录（ACL 裁决用）；
 * owner=空间算谁头上（统计计费用）——工单附件挂工单[business]、空间算部门[owner]。</p>
 *
 * @param id              主键
 * @param tenantId        租户（秒传硬边界——跨租户绝不复用）
 * @param fileId          不可猜测文件 ID（对外标识）
 * @param storageConfigId 存储配置 ID（定位到具体配置非仅类型——修 forge 问题 3）
 * @param storageType     local / s3
 * @param bucket          桶
 * @param objectKey       系统生成对象键（原始文件名永不入路径——同 objectKey 可多行引用[秒传]）
 * @param originalName    原始文件名（basename 已剥离）
 * @param extension      扩展名小写
 * @param contentType    MIME
 * @param size            字节
 * @param checksum        内容校验和（秒传键之一）
 * @param visibility      可见性四态
 * @param ownerType       归属类型（USER/DEPT/ORG/IM_GROUP/...开放枚举——Q4-Ext）
 * @param ownerId         归属 ID（owner_type=TENANT 恒 0——租户总量行）
 * @param businessType    业务类型（ACL 路由键）
 * @param businessId      业务 ID
 * @param uploaderId      上传者
 * @param groupId         分组
 * @param expireAt        过期时间（临时/导出文件——清理锚）
 * @param downloadCount   下载次数（只计 DOWNLOAD——浏览不刷[Q9]）
 * @param thumbnailObjectKey 缩略图键（列预留——功能 backlog）
 * @param deleted         逻辑删（三段式段 1）
 * @param deletedTime     删除时间（宽限期锚——段 2/3）
 * @param createTime      创建时间
 * @param updateTime      更新时间
 * @author lvpb
 */
public record FileMetadata(
        Long id,
        Long tenantId,
        String fileId,
        Long storageConfigId,
        String storageType,
        String bucket,
        String objectKey,
        String originalName,
        String extension,
        String contentType,
        long size,
        String checksum,
        FileVisibility visibility,
        String ownerType,
        Long ownerId,
        @Nullable String businessType,
        @Nullable String businessId,
        @Nullable Long uploaderId,
        @Nullable Long groupId,
        @Nullable LocalDateTime expireAt,
        long downloadCount,
        @Nullable String thumbnailObjectKey,
        boolean deleted,
        @Nullable LocalDateTime deletedTime,
        LocalDateTime createTime,
        LocalDateTime updateTime) {

    /**
     * owner_type 常量（开放枚举的已知值——业务可自定）。
     */
    public static final String OWNER_TENANT = "TENANT";
    public static final String OWNER_USER = "USER";
    public static final String OWNER_DEPT = "DEPT";
    public static final String OWNER_ORG = "ORG";
    public static final String OWNER_IM_GROUP = "IM_GROUP";
}
