package com.lvpb.scorpio.framework.log.model;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;

/**
 * 登录日志条目。
 *
 * @param id            主键
 * @param tenantId      租户
 * @param userId        用户
 * @param username      用户名
 * @param loginType     事件类型（LOGIN/LOGIN_FAILED/LOGOUT/KICKOUT）
 * @param success       是否成功
 * @param failureCode   失败码
 * @param failureReason 失败原因
 * @param clientIp      客户端 IP
 * @param location      地点
 * @param browser       浏览器（UA 解析）
 * @param os            操作系统（UA 解析）
 * @param userAgent     原始 UA
 * @param clientCode    OAuth/业务 clientId
 * @param clientType    端类型（ADMIN_WEB/APP/H5…）
 * @param clientName    客户端名称（可空，落库侧可按 clientId 补全）
 * @param loginMethod   登录方式（password/sms_code/qr_code/social…）
 * @param traceId       链路标识
 * @param loginTime     登录时间
 * @author lvpb
 * @since 2026-12-02
 */
public record LoginLogEntry(
        @Nullable Long id,
        @Nullable Long tenantId,
        @Nullable Long userId,
        @Nullable String username,
        String loginType,
        boolean success,
        @Nullable String failureCode,
        @Nullable String failureReason,
        @Nullable String clientIp,
        @Nullable String location,
        @Nullable String browser,
        @Nullable String os,
        @Nullable String userAgent,
        @Nullable String clientCode,
        @Nullable String clientType,
        @Nullable String clientName,
        @Nullable String loginMethod,
        @Nullable String traceId,
        LocalDateTime loginTime) {
}
