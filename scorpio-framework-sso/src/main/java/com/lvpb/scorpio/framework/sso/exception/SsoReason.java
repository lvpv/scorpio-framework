package com.lvpb.scorpio.framework.sso.exception;

import com.lvpb.scorpio.framework.core.exception.FrameworkReason;

/**
 * sso 机制失败原因（非对外 11 位码；协议拒绝归 CoreExceptionCode）。
 *
 * @author lvpb
 * @since 2026-11-27
 */
public enum SsoReason implements FrameworkReason {

    /** SsoClientProvider 未实现且 sa-token.sso-server.clients 未配置——认证中心零接入方，请实现 SPI 或配置官方 yml 注册表 */
    SSO_CLIENT_PROVIDER_REQUIRED("SsoClientProvider 未实现且 sa-token.sso-server.clients 未配置——认证中心零接入方，请实现 SPI 或配置官方 yml 注册表"),
    /** redirect 重定向地址无效 */
    SSO_REDIRECT_INVALID("redirect 重定向地址无效"),
    /** redirect 地址不在接入方白名单范围内 */
    SSO_REDIRECT_NOT_ALLOWED("redirect 地址不在接入方白名单范围内"),
    /** 接入方秘钥校验未通过 */
    SSO_SECRET_KEY_INVALID("接入方秘钥校验未通过"),
    /** SSO 票据无效或已过期 */
    SSO_TICKET_INVALID("SSO 票据无效或已过期"),
    /** 认证中心校验 ticket 未通过 */
    SSO_TICKET_CHECK_FAILED("认证中心校验 ticket 未通过"),
    /** 认证中心单点注销未通过 */
    SSO_LOGOUT_CHECK_FAILED("认证中心单点注销未通过"),
    /** 请求时间戳与服务器时间差距超出允许范围 */
    SSO_TIMESTAMP_INVALID("请求时间戳与服务器时间差距超出允许范围"),
    /** 请求签名校验未通过 */
    SSO_SIGN_INVALID("请求签名校验未通过"),
    /** SSO 通讯秘钥未配置 */
    SSO_SECRET_KEY_MISSING("SSO 通讯秘钥未配置"),
    /** SSO HTTP 请求处理器未配置 */
    SSO_SEND_REQUEST_MISSING("SSO HTTP 请求处理器未配置"),
    /** 该票据不属于当前接入方 */
    SSO_TICKET_NOT_OWNED("该票据不属于当前接入方"),
    /** SSO 认证中心地址未配置 */
    SSO_SERVER_URL_MISSING("SSO 认证中心地址未配置"),
    /** 接入方标识无效或未注册 */
    SSO_CLIENT_INVALID("接入方标识无效或未注册"),
    /** 未指定 redirect 参数且未配置 homeRoute 路由 */
    SSO_REDIRECT_TARGET_MISSING("未指定 redirect 参数且未配置 homeRoute 路由"),
    /** allow-url 允许地址配置无效 */
    SSO_ALLOW_URL_INVALID("allow-url 允许地址配置无效"),
    /** 未能找到指定类型的消息处理器 */
    SSO_MESSAGE_HANDLER_NOT_FOUND("未能找到指定类型的消息处理器"),
    /** 消息推送类型不能为空 */
    SSO_MESSAGE_TYPE_EMPTY("消息推送类型不能为空"),
    /** 消息推送地址无效 */
    SSO_PUSH_URL_INVALID("消息推送地址无效"),
    /** SSO 消息缺少必要参数 */
    SSO_MESSAGE_PARAM_MISSING("SSO 消息缺少必要参数"),
    /** SSO 协议处理异常 */
    SSO_ERROR("SSO 协议处理异常");

    private final String message;

    SsoReason(String message) {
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
        return "sso";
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
