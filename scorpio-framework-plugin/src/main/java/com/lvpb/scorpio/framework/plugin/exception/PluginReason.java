package com.lvpb.scorpio.framework.plugin.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * plugin 机制失败原因（非对外 11 位码；协议拒绝归 CoreExceptionCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum PluginReason implements FrameworkReason {

    /** 插件模块未启用 */
    PLUGIN_NOT_ENABLED("插件模块未启用"),
    /** 插件描述文件非法 */
    PLUGIN_DESCRIPTOR_INVALID("插件描述文件非法"),
    /** 插件描述校验失败 */
    PLUGIN_DESCRIPTOR_VALIDATION_FAILED("插件描述校验失败"),
    /** 插件要求的核心版本不兼容 */
    PLUGIN_CORE_INCOMPATIBLE("插件要求的核心版本不兼容"),
    /** 插件依赖缺失或存在循环 */
    PLUGIN_DEPENDENCY_INVALID("插件依赖缺失或存在循环"),
    /** 插件与已安装插件冲突 */
    PLUGIN_CONFLICT("插件与已安装插件冲突"),
    /** 功能未开放 */
    PLUGIN_FEATURE_DISABLED("功能未开放"),
    /** 插件包结构非法 */
    PLUGIN_PACKAGE_INVALID("插件包结构非法"),
    /** 插件包签名验证失败 */
    PLUGIN_SIGNATURE_REJECTED("插件包签名验证失败"),
    /** 插件运行时错误 */
    PLUGIN_RUNTIME_ERROR("插件运行时错误");

    private final String message;

    PluginReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "plugin";
    }

    @Override
    public String reason() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
