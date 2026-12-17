package com.lvpb.scorpio.framework.core.exception;

import lombok.Getter;

/**
 * core 共享异常码（AAA=000）。协议级共用，各能力模块不再自备对外码表。
 *
 * @author lvpb
 * @since 2026-11-27
 */
@Getter
public enum CoreExceptionCode implements ExceptionCode {

    /** 参数无效 */
    INVALID_PARAM(10000001001L, "参数无效"),
    /** 缺少必要参数 */
    MISSING_PARAM(10000001002L, "缺少必要参数"),
    /** 参数类型不匹配 */
    PARAM_TYPE_MISMATCH(10000001003L, "参数类型不匹配"),
    /** 接口不存在 */
    API_NOT_FOUND(10000001004L, "接口不存在"),
    /** 通用业务失败 */
    BUSINESS_ERROR(10000001005L, "业务处理失败"),
    /** 请求体不可解析 */
    BODY_NOT_READABLE(10000001006L, "请求体不可解析"),
    /** 数据校验未通过 */
    DATA_VALIDATION_FAILED(10000001007L, "数据校验未通过"),
    /** 请求体过大；HTTP 413 */
    REQUEST_BODY_TOO_LARGE(10000001008L, "请求体过大") {
        /** {@inheritDoc} */
        @Override
        public int httpStatus() {
            return 413;
        }
    },

    /** 未登录或登录已过期 */
    UNAUTHORIZED(10000002001L, "未登录或登录已过期"),
    /** Token 无效 */
    TOKEN_INVALID(10000002002L, "Token 无效"),
    /** 无操作权限 */
    FORBIDDEN(10000002003L, "无操作权限"),
    /** 请求过于频繁 */
    TOO_MANY_REQUESTS(10000002004L, "请求过于频繁"),
    /** 重复提交 */
    DUPLICATE_SUBMIT(10000002005L, "请勿重复提交"),
    /** 访问令牌已过期 */
    TOKEN_EXPIRED(10000002007L, "访问令牌已过期"),
    /** 客户端身份未获授权；HTTP 401 */
    CLIENT_UNAUTHORIZED(10000002008L, "客户端身份未获授权") {
        /** {@inheritDoc} */
        @Override
        public int httpStatus() {
            return 401;
        }
    },

    /** 数据不存在 */
    DATA_NOT_FOUND(10000003001L, "数据不存在"),
    /** 数据已存在 */
    DATA_EXISTS(10000003002L, "数据已存在"),
    /** 数据被引用，无法删除 */
    DATA_REFERENCED(10000003003L, "数据被引用，无法删除"),
    /** 资源冲突 */
    RESOURCE_CONFLICT(10000003004L, "资源冲突"),
    /** 数据完整性违例 */
    DATA_INTEGRITY_VIOLATION(10000003005L, "数据完整性违例"),
    /** 并发修改冲突 */
    CONCURRENT_MODIFY_CONFLICT(10000003006L, "并发修改冲突"),

    /** 系统内部错误 */
    INTERNAL_ERROR(10000004001L, "系统内部错误"),
    /** 数据库操作失败 */
    DATABASE_ERROR(10000004002L, "数据库操作失败"),
    /** 远程调用失败 */
    REMOTE_CALL_FAILED(10000004003L, "远程调用失败"),
    /** 网络异常 */
    NETWORK_ERROR(10000004005L, "网络异常"),
    /** 第三方服务调用失败 */
    THIRD_PARTY_ERROR(10000004007L, "第三方服务调用失败"),
    /** 服务暂不可用 */
    SERVICE_UNAVAILABLE(10000004008L, "服务暂不可用"),
    /** 未知错误 */
    UNKNOWN_ERROR(10000004999L, "未知错误"),

    /** 可靠事件未开，或没有 OutboxStore */
    EVENT_RELIABLE_NOT_SUPPORTED(10000005001L, "可靠投递未启用或未提供 OutboxStore"),
    /** 租户上下文缺失 */
    TENANT_REQUIRED(10000005002L, "租户上下文缺失"),
    /** 中间件服务不可用；HTTP 503 */
    MIDDLEWARE_UNAVAILABLE(10000005003L, "中间件服务不可用") {
        /** {@inheritDoc} */
        @Override
        public int httpStatus() {
            return 503;
        }
    };

    /** 11 位异常码数值 */
    private final long code;

    /** 默认文案 */
    private final String message;

    CoreExceptionCode(long code, String message) {
        this.code = code;
        this.message = message;
    }

    /** {@inheritDoc} */
    @Override
    public long code() {
        return code;
    }

    /** {@inheritDoc} */
    @Override
    public String message() {
        return message;
    }
}
