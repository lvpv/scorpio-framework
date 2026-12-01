package com.lvpb.scorpio.framework.datapermission.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * datapermission 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum DatapermissionReason implements FrameworkReason {

    /** 四 SPI Provider 缺席——模块启用时 S-Fail */
    SPI_PROVIDER_REQUIRED("数据权限 SPI Provider 未注册——请提供表配置/用户范围等实现");

    private final String message;

    DatapermissionReason(String message) {
        this.message = message;
    }

    @Override
    public String module() {
        return "datapermission";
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
