package com.lvpb.scorpio.framework.core.exception;

/**
 * 机制失败原因。模块内枚举实现本接口，不进入 11 位对外码表。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public interface FrameworkReason {

    /**
     * 模块短名。
     *
     * @return 如 {@code core}、{@code id}、{@code mybatis}
     */
    String module();

    /**
     * 稳定原因标识，供日志与调用方分支。
     *
     * @return 如 {@code SPI_MISSING}、{@code AUDIT_FILL_FAILED}
     */
    String reason();

    /**
     * 可读说明。
     *
     * @return 面向运维/开发的说明文案
     */
    String message();
}
