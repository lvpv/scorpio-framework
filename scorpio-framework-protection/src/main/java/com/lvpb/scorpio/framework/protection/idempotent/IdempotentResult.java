package com.lvpb.scorpio.framework.protection.idempotent;

/**
 * 幂等结果信封（25 号 Q3——比 forge 简化的三字段）
 *
 * <p><b>删字段说明</b>（vs forge 五字段）：exception 删（失败不缓存不回放——
 * "失败重试是新请求"裁决）；requestId 删（仅日志用途——切面已带）。</p>
 *
 * @param executeTime 首次执行时间戳（毫秒——回放方可观测）
 * @param resultJson   结果 JSON（按方法返回类型的序列化形态——回放按
 *                     方法返回 JavaType 反序列化保真，修 LinkedHashMap 擦除坑）
 * @author lvpb
 */
public record IdempotentResult(long executeTime, String resultJson) {
}
