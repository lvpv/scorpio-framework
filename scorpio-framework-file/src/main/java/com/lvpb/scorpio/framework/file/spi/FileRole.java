package com.lvpb.scorpio.framework.file.spi;

/**
 * 文件角色（契约 23——附着 / 库文件双轨）。
 *
 * @author lvpb
 * @since 2026-12-13
 */
public enum FileRole {

    /**
     * 附着：列表字段、表单附件、富文本。打开时验登录 + 租户 + 父数据权限回调。
     * 不按库文件受众对外检索。
     */
    ATTACHED,

    /**
     * 库文件：文档中心 / 网盘 / 头像。按 {@link FileAudience} + 可选 Grant 执法。
     */
    LIBRARY
}
