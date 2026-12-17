package com.lvpb.scorpio.framework.id.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * id 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum IdReason implements FrameworkReason {

    /** 模块未启用却调用了发号 API */
    ID_NOT_ENABLED("ID 模块未启用"),

    /** CosId 引擎缺席且兜底档不可用 */
    ID_ENGINE_UNAVAILABLE("ID 引擎未就绪——请检查 cosid.* 配置"),

    /** nextFormatted 所需 bizKey 配置缺失 */
    ID_SEQUENCE_CONFIG_MISSING("序列配置缺失"),

    /** 号段超过 maxValue */
    ID_SEQUENCE_EXHAUSTED("序列号段已耗尽"),

    /** MP 桥未启用却走到 ASSIGN_ID 依赖路径 */
    ID_MYBATIS_BRIDGE_NOT_ENABLED("MyBatis 桥未启用");

    /** 可读说明 */
    private final String message;

    /**
     * @param message 可读说明
     */
    IdReason(String message) {
        this.message = message;
    }

    /**
     * 失败原因所属模块的短名。
     *
     * @return 模块短名
     */
    @Override
    public String module() {
        return "id";
    }

    /**
     * 稳定原因名，取枚举常量名。
     *
     * @return 原因名
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 给人和日志看的说明。
     *
     * @return 可读说明
     */
    @Override
    public String message() {
        return message;
    }
}