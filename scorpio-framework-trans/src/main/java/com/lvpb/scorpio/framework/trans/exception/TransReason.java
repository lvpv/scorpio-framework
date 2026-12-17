package com.lvpb.scorpio.framework.trans.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * trans 机制失败原因（非对外 11 位码）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum TransReason implements FrameworkReason {

    /** 翻译模块未启用 */
    TRANS_NOT_ENABLED("翻译模块未启用"),
    /** 翻译来源冲突或缺失 */
    TRANS_FIELD_CONFIG_CONFLICT("翻译字段配置冲突：数据源必须且只能指定一种"),
    /** 展示名 Provider 类型注册冲突 */
    TRANS_PROVIDER_TYPE_CONFLICT("展示名 Provider 类型注册冲突"),
    /** 翻译数据源查询失败 */
    TRANS_PROVIDER_FAILED("翻译数据源查询失败"),
    /** maskType 已配置但脱敏没有成功，禁止回落明文 */
    TRANS_MASK_REQUIRED("脱敏未完成，拒绝回落明文");

    private final String message;

    TransReason(String message) {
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
        return "trans";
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
