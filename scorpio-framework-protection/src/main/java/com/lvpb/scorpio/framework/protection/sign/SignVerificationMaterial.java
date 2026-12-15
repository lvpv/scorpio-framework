package com.lvpb.scorpio.framework.protection.sign;

/**
 * 验签材料（25 号 Q4——API 材料化裁决）
 *
 * <p><b>材料化</b>（非 MVC 类型绑定——Interceptor/openapi 网关/非 HTTP 通道
 * 均可构造）：</p>
 * <ul>
 *   <li>appId：签名头 X-App-Id</li>
 *   <li>timestamp：毫秒 epoch（签名头 X-Timestamp）</li>
 *   <li>nonce：随机串（签名头 X-Nonce——白名单 8~64 位）</li>
 *   <li>method：HTTP 方法大写</li>
 *   <li>uri：签名用的 URI 字符串。拦截器传请求路径（不含 query）；
 *   open 传入 path + 规范化 query（字段名仍是 uri）</li>
 *   <li>bodyDigest：{@code sha256hex(body)}——空 body 用空串摘要（JSON Body
 *   验签 backlog 要点：原文摘要进签名串，防签名与体分离篡改）</li>
 *   <li>signature：调用方 HMAC-SHA256 hex（签名头 X-Signature）</li>
 * </ul>
 *
 * @param appId       应用 ID
 * @param timestamp   时间戳（毫秒）
 * @param nonce       一次性随机串
 * @param method      HTTP 方法（大写）
 * @param uri         签名 URI（拦截器为路径；open 可含规范化 query）
 * @param bodyDigest  body 摘要 hex
 * @param signature   签名 hex
 * @author lvpb
 */
public record SignVerificationMaterial(
        String appId,
        long timestamp,
        String nonce,
        String method,
        String uri,
        String bodyDigest,
        String signature) {
}
