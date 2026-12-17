package com.lvpb.scorpio.framework.oauth.constant;

import com.lvpb.scorpio.framework.core.exception.ExceptionCode;
import lombok.Getter;

/**
 * OAuth 模块对外业务码（AAA=010）。
 *
 * <p>授权页探测专用：HTTP 始终 200，用 body.code 驱动前端跳登录/确认，
 * 避免与 HTTP 401 / {@code CoreExceptionCode.UNAUTHORIZED} 混淆。</p>
 *
 * @author lvpb
 * @since 2026-12-09
 */
@Getter
public enum OauthExceptionCode implements ExceptionCode {

    /** 授权前未登录 → 前端跳统一登录页 */
    AUTHORIZE_NEED_LOGIN(10010020001L, "授权前请先登录"),

    /** 已登录但需用户确认授权 → 前端展示同意页 */
    AUTHORIZE_NEED_CONFIRM(10010020002L, "需要用户确认授权");

    private final long code;
    private final String message;

    OauthExceptionCode(long code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 按接口约定实现。
     *
     * {@inheritDoc}
     *
     * @return 数值
     */
    @Override
    public long code() {
        return code;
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
