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

    INVALID_PARAM(10000001001L, "参数无效"),
    MISSING_PARAM(10000001002L, "缺少必要参数"),
    PARAM_TYPE_MISMATCH(10000001003L, "参数类型不匹配"),
    API_NOT_FOUND(10000001004L, "接口不存在"),
    BUSINESS_ERROR(10000001005L, "业务处理失败"),
    BODY_NOT_READABLE(10000001006L, "请求体不可解析"),
    DATA_VALIDATION_FAILED(10000001007L, "数据校验未通过"),
    /** 请求体过大；HTTP 413 */
    REQUEST_BODY_TOO_LARGE(10000001008L, "请求体过大") {
        @Override
        public int httpStatus() {
            return 413;
        }
    },

    UNAUTHORIZED(10000002001L, "未登录或登录已过期"),
    TOKEN_INVALID(10000002002L, "Token 无效"),
    FORBIDDEN(10000002003L, "无操作权限"),
    TOO_MANY_REQUESTS(10000002004L, "请求过于频繁"),
    DUPLICATE_SUBMIT(10000002005L, "请勿重复提交"),
    TOKEN_EXPIRED(10000002007L, "访问令牌已过期"),
    CLIENT_UNAUTHORIZED(10000002008L, "客户端身份未获授权"),

    DATA_NOT_FOUND(10000003001L, "数据不存在"),
    DATA_EXISTS(10000003002L, "数据已存在"),
    DATA_REFERENCED(10000003003L, "数据被引用，无法删除"),
    RESOURCE_CONFLICT(10000003004L, "资源冲突"),
    DATA_INTEGRITY_VIOLATION(10000003005L, "数据完整性违例"),
    CONCURRENT_MODIFY_CONFLICT(10000003006L, "并发修改冲突"),

    INTERNAL_ERROR(10000004001L, "系统内部错误"),
    DATABASE_ERROR(10000004002L, "数据库操作失败"),
    REMOTE_CALL_FAILED(10000004003L, "远程调用失败"),
    NETWORK_ERROR(10000004005L, "网络异常"),
    THIRD_PARTY_ERROR(10000004007L, "第三方服务调用失败"),
    SERVICE_UNAVAILABLE(10000004008L, "服务暂不可用"),
    UNKNOWN_ERROR(10000004999L, "未知错误"),

    EVENT_RELIABLE_NOT_SUPPORTED(10000005001L, "可靠事件投递需要引入 scorpio-framework-mq 模块"),
    TENANT_REQUIRED(10000005002L, "租户上下文缺失"),
    MIDDLEWARE_UNAVAILABLE(10000005003L, "中间件服务不可用");

    private final long code;
    private final String message;

    CoreExceptionCode(long code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public long code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }
}
