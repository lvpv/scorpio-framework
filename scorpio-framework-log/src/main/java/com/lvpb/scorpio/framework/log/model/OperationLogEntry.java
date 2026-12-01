package com.lvpb.scorpio.framework.log.model;

import org.jspecify.annotations.Nullable;

import java.time.LocalDateTime;

/**
 * 操作日志条目（39 号 Q6——36 号卡 5.2 全 26 字段）。
 *
 * @param id              主键
 * @param tenantId        租户
 * @param userId          用户
 * @param username        用户名
 * @param operatorName    操作人姓名
 * @param moduleCode      模块编码（@OperationLog.module）
 * @param operationType   操作类型
 * @param operationDesc   操作描述
 * @param pagePath        页面路径（展示字段——客户端 Header 不可作可信审计事实）
 * @param pageTitle       页面标题（同上）
 * @param requestId       请求标识（scorpio 单概念预留位——core Q-F1-01 废
 *                        requestId 双概念，采集恒 null，排障检索走 traceId）
 * @param traceId         链路标识（排障串联）
 * @param httpMethod      HTTP 方法
 * @param requestUrl      请求 URL
 * @param requestParams   请求参数（脱敏+截断快照——默认 null 红线）
 * @param responseResult  响应结果（同上——默认 null）
 * @param beforeData      前数据（AuditContext 显式设置——脱敏）
 * @param afterData       后数据（同上）
 * @param diffData        差异数据（同上）
 * @param status          状态（成功/失败）
 * @param errorCode       错误码（失败时）
 * @param errorMsg        错误消息（截断）
 * @param clientIp        客户端 IP（LogRequestCollector 采集）
 * @param location        地点（ip2region——解析失败不影响主体）
 * @param userAgent       UA
 * @param clientCode      客户端类型
 * @param durationMs      耗时毫秒
 * @param operationTime   操作时间
 * @author lvpb
 */
public record OperationLogEntry(
        @Nullable Long id,
        @Nullable Long tenantId,
        @Nullable Long userId,
        @Nullable String username,
        @Nullable String operatorName,
        String moduleCode,
        String operationType,
        @Nullable String operationDesc,
        @Nullable String pagePath,
        @Nullable String pageTitle,
        @Nullable String requestId,
        @Nullable String traceId,
        @Nullable String httpMethod,
        @Nullable String requestUrl,
        @Nullable String requestParams,
        @Nullable String responseResult,
        @Nullable String beforeData,
        @Nullable String afterData,
        @Nullable String diffData,
        boolean status,
        @Nullable String errorCode,
        @Nullable String errorMsg,
        @Nullable String clientIp,
        @Nullable String location,
        @Nullable String userAgent,
        @Nullable String clientCode,
        long durationMs,
        LocalDateTime operationTime) {
}
