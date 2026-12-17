package com.lvpb.scorpio.framework.file.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * file 机制失败原因（非对外 11 位码——校验/ACL/台账/存储配置）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum FileReason implements FrameworkReason {

    /** 文件不存在 */
    FILE_NOT_FOUND("文件不存在"),
    /** 文件名非法 */
    FILE_NAME_INVALID("文件名非法"),
    /** 文件类型不允许 */
    FILE_TYPE_FORBIDDEN("文件类型不允许"),
    /** 文件内容与声明类型不符 */
    FILE_TYPE_MISMATCH("文件内容与声明类型不符"),
    /** 文件大小超过上限 */
    FILE_TOO_LARGE("文件大小超过上限"),
    /** 存储空间不足 */
    FILE_QUOTA_EXCEEDED("存储空间不足"),
    /** 无权访问该文件 */
    FILE_ACCESS_DENIED("无权访问该文件"),
    /** 缺少租户上下文（不回落平台租户） */
    FILE_TENANT_REQUIRED("缺少租户上下文"),
    /** 上传会话已过期——已传分片已清理，请重新上传 */
    FILE_UPLOAD_SESSION_EXPIRED("上传会话已过期——已传分片已清理，请重新上传"),
    /** 上传会话不存在 */
    FILE_UPLOAD_SESSION_NOT_FOUND("上传会话不存在"),
    /** 文件未通过安全扫描 */
    FILE_INFECTED("文件未通过安全扫描"),
    /** 存储配置不可用 */
    FILE_STORAGE_CONFIG_REQUIRED("存储配置不可用"),
    /** 存储配置使用了 S3 类型但 AWS SDK 不在场——请引入依赖或改用 local */
    FILE_S3_SDK_REQUIRED("存储配置使用了 S3 类型但 AWS SDK 不在场——请引入依赖或改用 local"),
    /** 预签名请求非法 */
    FILE_PRESIGN_INVALID("预签名请求非法"),
    /** 分片不完整 */
    FILE_PARTS_INCOMPLETE("分片不完整"),
    /** 文件台账设施缺失——library/ops 五 Store 均为必需 */
    FILE_STORE_REQUIRED("文件台账设施缺失——library/ops 须提供 Store 或显式 profile；path 档勿注册台账 Store"),
    /** 当前 profile 不支持该 API */
    FILE_PROFILE_UNSUPPORTED("当前 scorpio.file.profile 不支持该操作"),
    /** profile / Store / governance / domain 等装配冲突 */
    FILE_PROFILE_MISCONFIGURED("scorpio.file.profile 或相关配置冲突"),
    /** path 档缺少合法 domain */
    FILE_DOMAIN_REQUIRED("path 档须配置 scorpio.file.domain（scheme://host[:port]，无路径）"),
    /** 禁止的历史配置键 */
    FILE_LEGACY_KEY_FORBIDDEN("禁止 scorpio.file.simple-mode / endpoint-enabled，请改用 profile"),
    /** FPC1 密文无法解密（crypto 缺席或解密失败） */
    FILE_SECRET_DECRYPT_FAILED("存储密钥为 FPC1 密文，但解密不可用");

    private final String message;

    FileReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块名。
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "file";
    }

    /**
     * 返回原因码。
     *
     * @return 文本
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 返回默认说明。
     *
     * @return 文本
     */
    @Override
    public String message() {
        return message;
    }
}
