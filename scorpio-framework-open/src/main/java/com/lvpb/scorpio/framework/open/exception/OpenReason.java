package com.lvpb.scorpio.framework.open.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * open 机制失败原因（非对外 11 位码；协议拒绝归 CoreExceptionCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum OpenReason implements FrameworkReason {

    /** 幂等键缺失或格式非法——Idempotency-Key 头必填（8~128 位字母数字._:-） */
    OPEN_IDEMPOTENCY_KEY_INVALID("幂等键缺失或格式非法——Idempotency-Key 头必填（8~128 位字母数字._:-）"),
    /** 同幂等键请求正在执行中——请稍后重试 */
    OPEN_IDEMPOTENCY_CONFLICT("同幂等键请求正在执行中——请稍后重试"),
    /** 同幂等键的请求体与首次不一致 */
    OPEN_IDEMPOTENCY_PAYLOAD_MISMATCH("同幂等键的请求体与首次不一致"),
    /** 开放防线依赖 Redis 底座——请引入 scorpio-framework-cache 或设置 scorpio.open.enabled=false 关闭开放接入 */
    OPEN_REDIS_REQUIRED("开放防线依赖 Redis 底座——请引入 scorpio-framework-cache 或设置 scorpio.open.enabled=false 关闭开放接入"),
    /** 开放动态策略行非法——请检查 OpenApiPolicyStore 返回数据 */
    OPEN_POLICY_INVALID("开放动态策略行非法——请检查 OpenApiPolicyStore 返回数据"),
    /** 开放请求 body 超过上限（1MB） */
    OPEN_BODY_TOO_LARGE("开放请求 body 超过上限（1MB）");

    private final String message;

    OpenReason(String message) {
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
        return "open";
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
