package com.lvpb.scorpio.framework.auth.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * auth 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-12-04
 */
public enum AuthReason implements FrameworkReason {

    /** 业务未实现 AuthProvider */
    AUTH_PROVIDER_REQUIRED("AuthProvider 未注册——引入 scorpio-framework-auth 必须由业务（identity）实现"),

    /** 同进程注册了多个 AuthProvider */
    AUTH_PROVIDER_DUPLICATE("AuthProvider 只能有一个——多个示例/模块勿同时 ComponentScan");

    private final String message;

    AuthReason(String message) {
        this.message = message;
    }

    /**
     * 返回模块编号，用于拼异常码。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String module() {
        return "auth";
    }

    /**
     * 返回原因短语。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String reason() {
        return name();
    }

    /**
     * 返回给调用方看的说明。
     *
     * {@inheritDoc}
     *
     * @return 文本
     */
    @Override
    public String message() {
        return message;
    }
}
