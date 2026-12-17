package com.lvpb.scorpio.framework.open.idempotency;

import org.jspecify.annotations.Nullable;

/**
 * 幂等 HTTP 响应快照（状态码 + Content-Type + 请求体摘要 + 响应字节）。
 *
 * @param status      HTTP 状态码
 * @param contentType Content-Type（可空）
 * @param bodyDigest  首次请求体 SHA-256 hex（冲突检测）
 * @param body        响应字节
 * @author lvpb
 * @since 2026-12-16
 */
public record IdempotencySnapshot(
        int status,
        @Nullable String contentType,
        String bodyDigest,
        byte[] body) {
}
