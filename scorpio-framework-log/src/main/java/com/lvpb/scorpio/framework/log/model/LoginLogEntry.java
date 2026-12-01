package com.lvpb.scorpio.framework.log.model;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 登录日志条目（39 号 Q6——16 字段）。
 *
 * @param id           主键
 * @param tenantId     租户
 * @param userId       用户
 * @param username     用户名
 * @param loginType    登录类型
 * @param success      是否成功
 * @param failureCode  失败码（AuthLoginFailureEvent 携带）
 * @param failureReason 失败原因
 * @param clientIp     客户端 IP
 * @param location     地点
 * @param browser      浏览器（UA 解析）
 * @param os           操作系统（UA 解析）
 * @param userAgent    原始 UA
 * @param clientCode   客户端类型
 * @param traceId      链路标识
 * @param loginTime    登录时间
 * @author lvpb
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
        @Nullable String traceId,
        LocalDateTime loginTime) {
}
