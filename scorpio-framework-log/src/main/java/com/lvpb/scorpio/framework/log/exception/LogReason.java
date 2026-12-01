package com.lvpb.scorpio.framework.log.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * log 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum LogReason implements FrameworkReason {

    /** 模块未启用却发起编程式日志调用 */
    LOG_NOT_ENABLED("日志模块未启用"),

    /** LogStore SPI 缺席 */
    LOG_STORE_UNAVAILABLE("日志存储未就绪——请实现 LogStore SPI"),

    /** 关键投递失败（如 SYNC 同事务审计失败） */
    LOG_DELIVERY_FAILED("关键日志投递失败");

    /** 可读说明 */
    private final String message;

    /**
     * @param message 可读说明
     */
    LogReason(String message) {
        this.message = message;
    }

    /**
     * @return 模块短名
     */
    @Override
    public String module() {
        return "log";
    }

    /**
     * @return 稳定原因名（枚举常量名）
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * @return 可读说明
     */
    @Override
    public String message() {
        return message;
    }
}
