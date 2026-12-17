package com.lvpb.scorpio.framework.protection.idempotent;

/**
 * 幂等结果信封
 *
 * 只保存成功结果。失败不写入，因此没有异常字段。
 *
 * @param executeTime 首次执行时间戳，毫秒
 * @param resultJson 结果 JSON。回放时按方法返回类型反序列化，避免变成 Map
 * @author lvpb
 * @since 2026-11-27
 */
public record IdempotentResult(long executeTime, String resultJson) {
}