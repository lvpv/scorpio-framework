package com.lvpb.scorpio.framework.log.model;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 安全日志条目（39 号 Q6——12 字段含哈希链预留位）。
 *
 * @param id          主键
 * @param tenantId    租户
 * @param userId      用户（可空——匿名攻击场景）
 * @param username    用户名
 * @param eventType   事件类型
 * @param severity    严重级
 * @param resource    资源（受影响的接口/对象）
 * @param action      动作（拒绝/锁定/限流）
 * @param result      结果（REJECTED/LOCKED/LIMITED）
 * @param reason      原因（元数据级——不含攻击 payload）
 * @param clientIp    客户端 IP
 * @param userAgent   UA
 * @param requestId   请求标识（scorpio 单概念预留位——core Q-F1-01 废
 *                  requestId 双概念，采集恒 null，排障检索走 traceId）
 * @param traceId     链路标识
 * @param eventTime   事件时间
 * @param prevHash    前条哈希（防篡改链——首期关闭预留字段位，36 号决策⑪）
 * @param entryHash   本条哈希（同上）
 * @author lvpb
 */
public record SecurityLogEntry(
        @Nullable Long id,
        @Nullable Long tenantId,
        @Nullable Long userId,
        @Nullable String username,
        String eventType,
        String severity,
        @Nullable String resource,
        @Nullable String action,
        @Nullable String result,
        @Nullable String reason,
        @Nullable String clientIp,
        @Nullable String userAgent,
        @Nullable String requestId,
        @Nullable String traceId,
        LocalDateTime eventTime,
        @Nullable String prevHash,
        @Nullable String entryHash) {
}
