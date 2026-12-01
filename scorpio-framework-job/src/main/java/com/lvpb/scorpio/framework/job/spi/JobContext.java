package com.lvpb.scorpio.framework.job.spi;

import cn.hutool.core.util.ObjectUtil;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * 任务执行上下文（30 号 Q1/Q3——处理器可见的全部执行环境）。
 *
 * <p>租户唯一来源：配置快照（{@link #tenantId()}）——处理器禁止自行从请求
 * 上下文获取租户（Q3 红线；框架已在执行前注入 TenantContext，业务直接读
 * 即可——本字段是显式契约面）。</p>
 *
 * @param jobConfigId 任务配置 ID
 * @param executionId 执行记录 ID
 * @param tenantId    租户（平台任务=1）
 * @param jobName     逻辑任务名
 * @param triggerType 触发类型（SCHEDULED/MANUAL/OPEN_API/RETRY/RECOVERY）
 * @param operator    手动触发人（MANUAL 时有值）
 * @param params      任务参数（配置的 param 字符串解析——键值约定由业务自定）
 * @param traceId     链路追踪（执行边界签发）
 * @param retried     当前是第几次执行（1=首次，2+=重试——Q7 计数）
 * @author lvpb
 */
public record JobContext(
        Long jobConfigId,
        Long executionId,
        Long tenantId,
        String jobName,
        String triggerType,
        @Nullable String operator,
        @Nullable String params,
        @Nullable String traceId,
        int retried) {

    /**
     * 参数便捷解析（JSON Map 形态——业务参数约定为 JSON 对象时用）。
     *
     * @return 参数 Map；无参数或非 JSON 空表
     */
    public Map<String, Object> paramsAsMap() {
        if (ObjectUtil.isNull(params) || params.isBlank()) {
            return Map.of();
        }
        try {
            return com.lvpb.scorpio.framework.core.util.JsonUtils.toMap(params);
        } catch (Exception e) {
            return Map.of();
        }
    }
}
