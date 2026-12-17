package com.lvpb.scorpio.framework.file.spi;

import com.lvpb.scorpio.framework.file.store.FileMetadata;

/**
 * 附着文件的父数据权限回调（契约 23——文件模块不解释业务规则）。
 *
 * <p>打开 ATTACHED 稳定地址时：已登录 + 同租户之后，任一 {@link #supports} 的回调
 * {@link #canRead} 为真才放行。未注册回调则失败关闭。</p>
 *
 * @author lvpb
 * @since 2026-12-13
 */
public interface AttachedAccessCallback {

    /**
     * 本回调是否认领该文件（通常按 businessType 元数据）。
     *
     * @param metadata 文件
     * @return true 时参与本次访问判断
     */
    boolean supports(FileMetadata metadata);

    /**
     * 父数据 / 字段是否允许当前主体读取。
     *
     * @param context  请求侧
     * @param metadata 文件
     * @return true 放行
     */
    boolean canRead(FileAccessContext context, FileMetadata metadata);

    /**
     * 父数据是否允许删除 / 覆盖。缺省与读相同。
     *
     * @param context  请求侧
     * @param metadata 文件
     * @return true 放行
     */
    default boolean canWrite(FileAccessContext context, FileMetadata metadata) {
        return canRead(context, metadata);
    }
}
