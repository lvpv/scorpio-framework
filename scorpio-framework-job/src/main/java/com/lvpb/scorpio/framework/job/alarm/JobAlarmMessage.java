package com.lvpb.scorpio.framework.job.alarm;

import org.jspecify.annotations.Nullable;

/**
 * 任务告警消息（红线内元数据）。
 *
 * <p><b>红线</b>：不含任务参数/完整异常栈/敏感配置——告警流向低权限扩散面
 * （邮件/IM 群/第三方 webhook），只给摘要+详情入口。</p>
 *
 * @param jobName     任务名
 * @param tenantId    租户
 * @param executionId 执行 ID（详情入口锚）
 * @param failedAt    失败时间
 * @param reason      失败摘要（截断）
 * @param target      通知目标（地址簿分发时的目标——渠道实现消费）
 * @author lvpb
 * @since 2026-12-02
 */
public record JobAlarmMessage(
        String jobName,
        Long tenantId,
        @Nullable Long executionId,
        String failedAt,
        @Nullable String reason,
        @Nullable String target) {
}
