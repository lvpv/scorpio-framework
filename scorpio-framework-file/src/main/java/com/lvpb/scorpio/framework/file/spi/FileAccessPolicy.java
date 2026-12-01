package com.lvpb.scorpio.framework.file.spi;

import com.lvpb.scorpio.framework.file.store.FileMetadata;

/**
 * 文件访问策略 SPI（31 号 Q4——BUSINESS 态路由业务 ACL）。
 *
 * <p>businessType 路由（与 FileOwnerResolver 同键）；无策略时 BUSINESS 默认拒
 * （fail-closed——CONVENTIONS §7）；管理员兜底横切（任何态可读）。</p>
 *
 * @author lvpb
 */
public interface FileAccessPolicy {

    /**
     * 本策略服务的业务类型（路由键）。
     *
     * @return businessType
     */
    String businessType();

    /**
     * 读裁决（下载/预览/浏览前）。
     *
     * @param context  当前请求侧
     * @param metadata 目标文件
     * @return true 放行
     */
    boolean canRead(FileAccessContext context, FileMetadata metadata);

    /**
     * 写裁决（删除/覆盖前——防越权删他人附件）。
     *
     * @param context  当前请求侧
     * @param metadata 目标文件
     * @return true 放行
     */
    boolean canWrite(FileAccessContext context, FileMetadata metadata);
}
