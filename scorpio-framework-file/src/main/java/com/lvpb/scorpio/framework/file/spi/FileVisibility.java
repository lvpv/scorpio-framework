package com.lvpb.scorpio.framework.file.spi;

/**
 * 文件可见性四态（31 号 Q4——替 forge isPrivate 布尔）。
 *
 * @author lvpb
 */
public enum FileVisibility {

    /**
     * 公开素材——匿名可读（需显式设置，绝不做缺省值）
     */
    PUBLIC,

    /**
     * 租户内共享——当前租户成员可读
     */
    TENANT,

    /**
     * 私有——上传者+管理员可读（simple-mode 的缺省值）
     */
    PRIVATE,

    /**
     * 业务归属裁决——FileAccessPolicy 判断（平台形态缺省值；无策略默认拒 fail-closed）
     */
    BUSINESS
}
